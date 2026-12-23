package org.ywzj.vehicle.client.shader.light;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.ywzj.vehicle.api.client.light.DynamicLight;
import org.ywzj.vehicle.custom.part.data.LightUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.part.LightUnit;
import org.ywzj.vehicle.vehicle.part.PartUnit;

import java.util.Comparator;
import java.util.PriorityQueue;

final class VehicleLightRenderer {

    private static final int MAX_LAMPS = 128;
    private final PriorityQueue<Lamp> lamps = new PriorityQueue<>(Comparator.comparingDouble(Lamp::distance).reversed());

    private record Lamp(LightUnit unit, Matrix4f transform, Matrix4f toClip,
                        float distance, float daylight, float lensZ, boolean lens, boolean beam) {}

    void collect(AbstractVehicle vehicle, Vec3 camera, float partialTick, Matrix4f worldToClip, float sky, EffectLightBatch effects) {
        if (vehicle.isDestroyed() || vehicle.isInvisible()) {
            return;
        }
        float daylight = 0;
        Matrix4f transform = null;
        for (PartUnit<?> partUnit : vehicle.getPartUnits()) {
            if (!(partUnit instanceof LightUnit unit) || !unit.isActive()) {
                continue;
            }
            LightUnitData light = unit.getData();
            float range = light.getRange();
            if (transform == null) {
                BlockPos probe = BlockPos.containing(vehicle.getLightProbePosition(partialTick));
                daylight = sky * vehicle.level().getBrightness(LightLayer.SKY, probe) / 15f;
                Vec3 origin = vehicle.getPosition(partialTick).subtract(camera);
                Vec3 root = vehicle.centerOffset;
                transform = new Matrix4f().translation(origin.toVector3f())
                        .rotateAround(vehicle.rotYXZ(partialTick), (float) root.x, (float) root.y, (float) root.z);
            }
            Matrix4f lamp = unit.getLightTransform(transform, partialTick);
            var model = vehicle.getVehicleModelInstance();
            if (model != null && unit.getRenderBoneName() != null) {
                var bone = model.getBone(unit.getRenderBoneName());
                if (bone != null) {
                    var definition = bone.definition();
                    Vector3f pivot = new Vector3f(definition.pivotX(), definition.pivotY(), definition.pivotZ());
                    model.getGlobalTransform(bone.index()).transformPosition(pivot);
                    lamp.setTranslation(transform.transformPosition(pivot));
                }
            }
            Vector3f position = lamp.getTranslation(new Vector3f());
            float distance = position.length();
            if (light.getGlowRadius() > 0) {
                Vec3 center = camera.add(position.x, position.y, position.z);
                float strength = light.getIntensity() * (0.32f - 0.28f * daylight);
                effects.add(DynamicLight.point(center, unit.getColor(), light.getGlowRadius(), strength), 1, light.getLensRadius());
            }
            Matrix4f lightToClip = new Matrix4f(worldToClip).mul(lamp);
            float radius = light.getSize() * 5;
            float width = radius * light.getAspect();
            boolean lens = radius > 0 && lightToClip.m33() > 0 && worldToClip.testSphere(
                    position.x, position.y, position.z, Mth.sqrt(width * width + radius * radius));
            float beamWidth = 0.68f + unit.getSlope() * range;
            float beamHeight = 0.90f + unit.getSlope() * 0.53f * range;
            boolean beam = range > 0 && lightToClip.testAab(
                    -beamWidth, -beamHeight, 0, beamWidth, beamHeight, range);
            if (!lens && !beam) {
                continue;
            }
            if (lamps.size() == MAX_LAMPS) {
                if (distance >= lamps.peek().distance) {
                    continue;
                }
                lamps.poll();
            }
            float lensZ = lightToClip.m32();
            if (lens && light.getLensRadius() > 0 && distance > light.getLensRadius()) {
                position.mul(1 - light.getLensRadius() / distance);
                lensZ = worldToClip.transformProject(position).z * lightToClip.m33();
            }
            lamps.add(new Lamp(unit, lamp, lightToClip, distance, daylight, lensZ, lens, beam));
        }
    }

    boolean isEmpty() {
        return lamps.isEmpty();
    }

    void render(ShaderInstance shader, Vec3 camera) {
        while (!lamps.isEmpty()) {
            Lamp lamp = lamps.remove();
            LightUnitData light = lamp.unit.getData();
            float intensity = light.getIntensity();
            shader.safeGetUniform("LightToClip").set(lamp.toClip);
            shader.safeGetUniform("LightColor").set(lamp.unit.getColor().toVector3f());
            shader.safeGetUniform("Lens").set(light.getSize(), intensity * (1 - 0.65f * lamp.daylight), light.getAspect(), lamp.lensZ);
            if (lamp.beam) {
                float slope = lamp.unit.getSlope();
                float strength = intensity * (0.12f - 0.11f * lamp.daylight);
                shader.safeGetUniform("ClipToLight").set(lamp.toClip.invert());
                shader.safeGetUniform("Beam").set(light.getRange(), slope, slope * 0.53f, strength);
                shader.safeGetUniform("Visibility").set(visibility(lamp.unit.getVehicle(), camera, lamp.transform, light.getRange(), slope));
            }
            drawLight(lamp.lens, lamp.beam);
        }
    }

    private static void drawLight(boolean lens, boolean beam) {
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        if (lens) {
            // 用负的 z 坐标标记灯罩四边形。
            vertex(buffer, -1, -1, -1);
            vertex(buffer, 1, -1, -1);
            vertex(buffer, 1, 1, -1);
            vertex(buffer, -1, 1, -1);
        }
        if (beam) {
            // 只绘制朝内的面，确保相机进入光照范围后仍能看到光照。
            for (int index : DynamicLightManager.INWARD_FACES) {
                vertex(buffer, (index & 1) * 2 - 1, (index & 2) - 1, index >> 2);
            }
        }
        tesselator.end();
    }

    // 在车灯高度水平扇形采样，避免下倾的光束将路面误判为遮挡物。
    private static float[] visibility(AbstractVehicle vehicle, Vec3 camera, Matrix4f lamp, float range, float slope) {
        Vec3 origin = camera.add(lamp.m30(), lamp.m31(), lamp.m32());
        float[] limits = new float[9];
        for (int i = 0; i < limits.length; i++) {
            float x = (i / 4f - 1) * (0.68f + range * slope);
            Vector3f ray = lamp.transformDirection(x, 0, range, new Vector3f());
            Vec3 end = origin.add(ray.x, Math.max(0, ray.y), ray.z);
            var hit = vehicle.level().clip(new ClipContext(origin, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, vehicle));
            limits[i] = (float) (range * hit.getLocation().distanceTo(origin) / Math.max(0.001, end.distanceTo(origin)));
        }
        return limits;
    }

    private static void vertex(BufferBuilder buffer, int x, int y, int z) {
        buffer.vertex(x, y, z).endVertex();
    }

}

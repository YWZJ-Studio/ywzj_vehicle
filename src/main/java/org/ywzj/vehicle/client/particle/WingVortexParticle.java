package org.ywzj.vehicle.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

@OnlyIn(Dist.CLIENT)
public final class WingVortexParticle extends Particle {

    private static final ResourceLocation TEXTURE = YwzjVehicle.modLocation("wing_vortex");
    private static final int SAMPLES = 4;
    private final Vec3 start;
    private final Vec3 end;
    private final Quaternionf startRotation;
    private final Quaternionf endRotation;
    private final Vector3f tip;
    private final float side;
    private final int emissionTick;
    private final TextureAtlasSprite sprite;

    public WingVortexParticle(AbstractVehicle vehicle, Vec3 offset) {
        super((ClientLevel) vehicle.level(), vehicle.getX(), vehicle.getY(), vehicle.getZ());
        start = vehicle.position(0).add(vehicle.centerOffset);
        end = vehicle.position().add(vehicle.centerOffset);
        startRotation = vehicle.rotYXZ(0);
        endRotation = vehicle.rotYXZ();
        tip = offset.subtract(vehicle.centerOffset).toVector3f();
        side = Math.signum(tip.x);
        emissionTick = vehicle.tickCount;
        lifetime = 24;
        TextureAtlas atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
        sprite = atlas.getSprite(TEXTURE);
        AABB bounds = new AABB(point(0, 0), point(1, 0));
        Vec3 center = bounds.getCenter();
        BlockPos pos = BlockPos.containing(center);
        if (level.hasChunkAt(pos) && level.getBlockState(pos).isSolidRender(level, pos)) {
            center = center.add(0, 1, 0);
        }
        setPos(center.x, center.y, center.z);
        setBoundingBox(bounds.inflate(1));
    }

    @Override
    public void tick() {
        if (++age >= lifetime) {
            remove();
        }
    }

    private Vec3 point(float t, float elapsed) {
        // 按释放时刻衔接相邻两段，左右翼反向卷起
        double phase = (emissionTick + (double) t) * 0.72 + side * 0.8;
        double angle = phase - elapsed * 0.18 + 0.35 * Math.sin(phase * 1.7);
        double radius = elapsed * 0.022;
        double x = side * radius * (Math.cos(angle) + 0.22 * Math.sin(phase * 4.3));
        double y = radius * (Math.sin(angle) + 0.18 * Math.cos(phase * 3.7) - 0.6);
        Quaternionf rotation = startRotation.slerp(endRotation, t, new Quaternionf());
        Vector3f local = new Vector3f(tip).add((float) x, (float) y, 0);
        return start.lerp(end, t).add(new Vec3(rotation.transform(local)));
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        // 每段只记录一刻的翼尖轨迹，新的一段画到当前帧的翼尖
        float limit = age == 0 ? partialTick : 1;
        int light = getLightColor(partialTick);
        Vec3 eye = camera.getPosition();
        float elapsed = age + partialTick;
        Vec3 from = point(0, elapsed).subtract(eye);
        Vec3 fromWidth = null;
        float progress = elapsed / lifetime;
        int count = Mth.ceil(limit * SAMPLES);
        for (int i = 1; i <= count; i++) {
            float t = Math.min((float) i / SAMPLES, limit);
            Vec3 to = point(t, elapsed - t).subtract(eye);
            Vec3 normal = to.cross(from).normalize();
            float nextProgress = (elapsed - t) / lifetime;
            // 沿尾迹看时，急弯处重新取朝向，避免带面翻折
            double width = 0.075 + 0.09 * progress;
            if (fromWidth == null || fromWidth.dot(normal) < width * 0.85) {
                fromWidth = normal.scale(width);
            }
            Vec3 toWidth = normal.scale(0.075 + 0.09 * nextProgress);
            vertex(buffer, from.add(fromWidth), sprite.getU0(), progress, light);
            vertex(buffer, from.subtract(fromWidth), sprite.getU1(), progress, light);
            vertex(buffer, to.subtract(toWidth), sprite.getU1(), nextProgress, light);
            vertex(buffer, to.add(toWidth), sprite.getU0(), nextProgress, light);
            from = to;
            fromWidth = toWidth;
            progress = nextProgress;
        }
    }

    private void vertex(VertexConsumer buffer, Vec3 point, float u, float progress, int light) {
        buffer.vertex(point.x, point.y, point.z).uv(u, sprite.getV(8))
                .color(1f, 1f, 1f, 0.78f * (1 - progress)).uv2(light).endVertex();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

}

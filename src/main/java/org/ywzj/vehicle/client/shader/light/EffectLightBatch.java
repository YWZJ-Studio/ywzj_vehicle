package org.ywzj.vehicle.client.shader.light;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.ywzj.vehicle.api.client.light.DynamicLight;

import java.util.Comparator;
import java.util.PriorityQueue;

final class EffectLightBatch {

    private static final int LIMIT = 32;
    // 每个光源占一个 mat4，顶点着色器只向片元着色器传递当前光源的数据。
    private static final float[] DATA = new float[LIMIT * 16];
    private final PriorityQueue<Entry> visible = new PriorityQueue<>(Comparator.comparingDouble(Entry::score));
    private final Vec3 camera;
    private final Matrix4f worldToClip;

    private record Entry(DynamicLight light, Vec3 center, float intensity, float sourceRadius, double score) {}

    EffectLightBatch(Vec3 camera, Matrix4f worldToClip) {
        this.camera = camera;
        this.worldToClip = worldToClip;
    }

    void add(DynamicLight light, float fade) {
        add(light, fade, 0);
    }

    void add(DynamicLight light, float fade, float sourceRadius) {
        if (fade <= 0 || !light.isValid()) return;
        Vec3 center = light.center().subtract(camera);
        float radius = light.radius();
        float extent = radius + (float) Math.sqrt(light.halfU().lengthSqr() + light.halfV().lengthSqr());
        float distance = (float) center.length();
        float intensity = light.intensity() * fade * Mth.clamp((96 + extent - distance) / 24, 0, 1);
        if (intensity < 0.001f || !worldToClip.testSphere((float) center.x, (float) center.y, (float) center.z, extent)) return;
        double score = intensity * extent / (distance + 1);
        if (visible.size() == LIMIT) {
            if (score <= visible.peek().score) return;
            visible.remove();
        }
        visible.add(new Entry(light, center, intensity, sourceRadius, score));
    }

    boolean isEmpty() {
        return visible.isEmpty();
    }

    void render(ShaderInstance shader) {
        shader.safeGetUniform("WorldToClip").set(worldToClip);
        shader.safeGetUniform("ClipToWorld").set(new Matrix4f(worldToClip).invert());
        Tesselator tesselator = Tesselator.getInstance();
        var buffer = tesselator.getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        int slot = 0;
        for (Entry entry : visible) {
            DynamicLight light = entry.light;
            int base = slot * 16;
            write(base, entry.center, light.radius());
            write(base + 4, light.halfU(), entry.sourceRadius);
            write(base + 8, light.halfV(), 0);
            write(base + 12, light.color(), entry.intensity);
            for (int i : DynamicLightManager.INWARD_FACES) {
                buffer.vertex((i & 1) * 2 - 1, (i & 2) - 1, (i >> 2) * 2 - 1).uv(slot, 0).endVertex();
            }
            slot++;
        }
        shader.safeGetUniform("Lights").set(DATA);
        tesselator.end();
    }

    private static void write(int offset, Vec3 value, float w) {
        DATA[offset] = (float) value.x;
        DATA[offset + 1] = (float) value.y;
        DATA[offset + 2] = (float) value.z;
        DATA[offset + 3] = w;
    }

}

package org.ywzj.vehicle.api.client.light;

import net.minecraft.world.phys.Vec3;

/**
 * 世界坐标系中的光源。点光源无半轴，线光源有一条半轴，矩形光源有两条互相垂直的半轴。
 * 半径表示从光源边缘向外的衰减距离。
 */
public record DynamicLight(Vec3 center, Vec3 halfU, Vec3 halfV, Vec3 color, float radius, float intensity) {

    public static DynamicLight point(Vec3 position, Vec3 color, float radius, float intensity) {
        return new DynamicLight(position, Vec3.ZERO, Vec3.ZERO, color, radius, intensity);
    }

    public static DynamicLight line(Vec3 start, Vec3 end, Vec3 color, float radius, float intensity) {
        Vec3 half = end.subtract(start).scale(0.5);
        return new DynamicLight(start.add(half), half, Vec3.ZERO, color, radius, intensity);
    }

    public static DynamicLight area(Vec3 center, Vec3 halfU, Vec3 halfV, Vec3 color, float radius, float intensity) {
        return new DynamicLight(center, halfU, halfV, color, radius, intensity);
    }

    public boolean isValid() {
        return radius > 0 && radius <= 64 && intensity > 0 && Float.isFinite(intensity)
                && Double.isFinite(center.lengthSqr()) && halfU.lengthSqr() <= 4096 && halfV.lengthSqr() <= 4096
                && Math.abs(halfU.dot(halfV)) < 1e-4 && Double.isFinite(color.lengthSqr())
                && color.x >= 0 && color.y >= 0 && color.z >= 0;
    }

}

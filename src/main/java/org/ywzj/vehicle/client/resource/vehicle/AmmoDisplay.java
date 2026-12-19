package org.ywzj.vehicle.client.resource.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class AmmoDisplay extends BaseDisplay {

    public static final Light DEFAULT_LIGHT = new Light(new Vec3(1, 0.72, 0.32), 5, 0.32f);
    private final boolean hasLight;
    private final boolean useDefaultRadius;
    private final Light light;

    /** 颜色使用线性 RGB，半径以方块为单位。半径或强度为零时关闭光源。 */
    public record Light(Vec3 color, float radius, float intensity) {

        public boolean enabled() {
            return radius > 0 && intensity > 0 && color.lengthSqr() > 0;
        }

    }

    public AmmoDisplay(AmmoDisplayPojo pojo) {
        super(pojo);
        Vec3 color = pojo.lightColor;
        boolean validColor = color != null && color.x >= 0 && color.x <= 1
                && color.y >= 0 && color.y <= 1 && color.z >= 0 && color.z <= 1;
        useDefaultRadius = pojo.lightRadius == null;
        light = new Light(validColor ? color : DEFAULT_LIGHT.color(),
                !useDefaultRadius && pojo.lightRadius >= 0 && pojo.lightRadius <= 64 ? pojo.lightRadius : DEFAULT_LIGHT.radius(),
                pojo.lightIntensity >= 0 && pojo.lightIntensity <= 8 ? pojo.lightIntensity : DEFAULT_LIGHT.intensity());
        hasLight = pojo.hasLight && light.enabled();
    }

    public boolean hasLight() {
        return hasLight;
    }

    public Light getLight() {
        return light;
    }

    public float getLightRadius(float caliber) {
        return useDefaultRadius && caliber > 0 && Float.isFinite(caliber)
                ? Mth.clamp(Mth.sqrt(caliber * 0.54f), 2f, 12f) : light.radius();
    }

}

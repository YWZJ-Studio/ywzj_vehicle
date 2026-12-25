package org.ywzj.vehicle.custom.part.data;

import net.minecraft.world.phys.Vec3;

public class LightUnitData extends SwitchableUnitData {

    public static final int MAX_RANGE = 256;
    protected Vec3 offset;
    protected Vec3 direction;
    protected Vec3 color;
    protected float range;
    protected float size;
    protected float lensRadius;
    protected float glowRadius;
    protected float aspect;
    protected float intensity;
    protected float spread;
    protected String group;
    protected boolean manualControl;
    protected boolean defaultOn;

    public LightUnitData(LightUnitPojo pojo) {
        super(pojo);
        offset = pojo.offset;
        direction = pojo.direction;
        color = pojo.color;
        range = pojo.range;
        size = pojo.size;
        lensRadius = pojo.lensRadius;
        glowRadius = pojo.glowRadius;
        aspect = pojo.aspect;
        intensity = pojo.intensity;
        spread = pojo.spread;
        group = pojo.group == null ? "" : pojo.group.trim();
        manualControl = pojo.manualControl;
        defaultOn = pojo.defaultOn;
    }

    public boolean isValid() {
        return offset != null && Double.isFinite(offset.lengthSqr())
                && direction != null && direction.lengthSqr() > 1e-6 && Double.isFinite(direction.lengthSqr())
                && color != null && color.x >= 0 && color.x <= 1 && color.y >= 0 && color.y <= 1 && color.z >= 0 && color.z <= 1
                && range >= 0 && range <= MAX_RANGE && size >= 0 && size <= 2
                && (size > 0 || glowRadius > 0 || range > 0)
                && lensRadius >= 0 && lensRadius <= 2 && glowRadius >= 0 && glowRadius <= 64
                && aspect >= 0.1f && aspect <= 10
                && intensity > 0 && intensity <= 8 && spread > 0 && spread < 80;
    }

    public Vec3 getOffset() {
        return offset;
    }

    public Vec3 getDirection() {
        return direction;
    }

    public Vec3 getColor() {
        return color;
    }

    public float getRange() {
        return range;
    }

    public float getSize() {
        return size;
    }

    public float getLensRadius() {
        return lensRadius;
    }

    public float getGlowRadius() {
        return glowRadius;
    }

    public float getAspect() {
        return aspect;
    }

    public float getIntensity() {
        return intensity;
    }

    public float getSpread() {
        return spread;
    }

    public String getGroup() {
        return group;
    }

    public boolean isManuallyControlled() {
        return manualControl;
    }

    public boolean isDefaultOn() {
        return defaultOn;
    }

}

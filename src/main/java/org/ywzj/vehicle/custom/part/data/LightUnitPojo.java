package org.ywzj.vehicle.custom.part.data;

import com.google.gson.annotations.SerializedName;
import net.minecraft.world.phys.Vec3;

public class LightUnitPojo extends SwitchableUnitPojo {

    @SerializedName("offset")
    public Vec3 offset;

    @SerializedName("direction")
    public Vec3 direction = new Vec3(0, -0.12, 1);

    @SerializedName("color")
    public Vec3 color = new Vec3(0.86, 0.93, 1);

    @SerializedName("range")
    public float range;

    @SerializedName("size")
    public float size = 0.15f;

    @SerializedName("lens_radius")
    public float lensRadius;

    @SerializedName("glow_radius")
    public float glowRadius;

    @SerializedName("aspect")
    public float aspect = 1;

    @SerializedName("intensity")
    public float intensity = 1;

    @SerializedName("spread")
    public float spread = 20;

    @SerializedName("group")
    public String group = "";

    @SerializedName("manual_control")
    public boolean manualControl = true;

    @SerializedName("default_on")
    public boolean defaultOn;

    public LightUnitPojo() {
        this.isSeat = false;
    }

}

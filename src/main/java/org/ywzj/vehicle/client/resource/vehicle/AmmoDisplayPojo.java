package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.world.phys.Vec3;

public class AmmoDisplayPojo extends BaseDisplayPojo {

    @SerializedName("light_color")
    public Vec3 lightColor = AmmoDisplay.DEFAULT_LIGHT.color();

    @SerializedName("light_radius")
    public float lightRadius = AmmoDisplay.DEFAULT_LIGHT.radius();

    @SerializedName("light_intensity")
    public float lightIntensity = AmmoDisplay.DEFAULT_LIGHT.intensity();

}

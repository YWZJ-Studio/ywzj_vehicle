package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;
import org.ywzj.vehicle.YwzjVehicle;

public class FixedWingVehicleDisplayPojo extends VehicleDisplayPojo {

    @SerializedName("afterburner_model")
    public Identifier afterburnerModel = YwzjVehicle.resourceLocation("ywzj_vehicle:effect/afterburner_flame");

    @SerializedName("afterburner_texture")
    public Identifier afterburnerTexture = YwzjVehicle.resourceLocation("ywzj_vehicle:textures/effect/afterburner_flame.png");

    @SerializedName("afterburner_animations")
    public Identifier afterburnerAnimations = YwzjVehicle.resourceLocation("ywzj_vehicle:effect/afterburner_flame.animation");

}

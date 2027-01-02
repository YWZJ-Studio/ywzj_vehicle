package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;
import org.ywzj.vehicle.client.resource.InternalAssets;

public class FixedWingVehicleDisplayPojo extends VehicleDisplayPojo {

    @SerializedName("afterburner_model")
    public ResourceLocation afterburnerModel = InternalAssets.AFTERBURNER_FLAME_MODEL;

    @SerializedName("afterburner_texture")
    public ResourceLocation afterburnerTexture = InternalAssets.AFTERBURNER_FLAME_TEXTURE;

    @SerializedName("afterburner_animations")
    public ResourceLocation afterburnerAnimations = InternalAssets.AFTERBURNER_FLAME_ANIMATION;

}

package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;

public class VehicleDisplayPojo extends BaseDisplayPojo {

    @SerializedName("cabin_model")
    public Identifier cabinModel;

    @SerializedName("cabin_texture")
    public Identifier cabinTexture;

}

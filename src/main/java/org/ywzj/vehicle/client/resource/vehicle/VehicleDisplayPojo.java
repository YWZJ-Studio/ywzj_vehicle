package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public class VehicleDisplayPojo extends BaseDisplayPojo {

    @SerializedName("cabin_model")
    public ResourceLocation cabinModel;

    @SerializedName("cabin_texture")
    public ResourceLocation cabinTexture;

    @SerializedName("key_hints")
    public List<KeyHint> keyHints;

    public static class KeyHint {

        @SerializedName("key")
        public String key;

        @SerializedName("texture")
        public ResourceLocation texture;

        @SerializedName("description")
        public String description;

    }

}

package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;

import java.util.List;

public class SightDisplayPojo {

    @SerializedName("ui")
    @JsonAdapter(VehicleUiPojo.ListDeserializer.class)
    public List<VehicleUiPojo> ui = List.of();

    @SerializedName("reticle_scales")
    public List<ReticleScale> reticleScales = List.of();

    public record ReticleScale(String id, @SerializedName("max_step") int maxStep) {}

}

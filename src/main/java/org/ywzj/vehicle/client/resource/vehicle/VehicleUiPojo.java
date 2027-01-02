package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.YwzjVehicle;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class VehicleUiPojo {

    @SerializedName("id")
    public ResourceLocation id;

    @SerializedName("script")
    public ResourceLocation script;

    @SerializedName("script_libraries")
    public List<ResourceLocation> scriptLibraries;

    @SerializedName("target")
    public Target target;

    @SerializedName("seat")
    public String seat;

    @SerializedName("view")
    public String view;

    @SerializedName("offset")
    public Vec3 offset = Vec3.ZERO;

    @SerializedName("rotation")
    public Vec3 rotation = Vec3.ZERO;

    @SerializedName("width")
    public float width = 1;

    @SerializedName("height")
    public Float height;

    @SerializedName("max_distance")
    public int maxDistance = 32;

    @SerializedName("depth_test")
    public boolean depthTest = true;

    public enum Target {
        @SerializedName("world") WORLD,
        @SerializedName("screen") SCREEN
    }

    public static class ListDeserializer implements JsonDeserializer<List<VehicleUiPojo>> {

        @Override
        public List<VehicleUiPojo> deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
            if (!json.isJsonArray()) {
                YwzjVehicle.LOGGER.warn("Expected a ui array, got {}", json);
                return List.of();
            }
            List<VehicleUiPojo> pages = new ArrayList<>();
            for (JsonElement entry : json.getAsJsonArray()) {
                try {
                    VehicleUiPojo page = context.deserialize(entry, VehicleUiPojo.class);
                    if (page != null) {
                        pages.add(page);
                    }
                } catch (RuntimeException e) {
                    YwzjVehicle.LOGGER.warn("Failed to parse UI {}", entry, e);
                }
            }
            return pages;
        }

    }

}

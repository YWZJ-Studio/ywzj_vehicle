package org.ywzj.vehicle.client.resource;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.jetbrains.annotations.UnmodifiableView;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.ModRegistries;
import org.ywzj.vehicle.api.scripts.ScriptContextFactory;
import org.ywzj.vehicle.client.resource.vehicle.BaseDisplay;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleUi;
import org.ywzj.vehicle.custom.ScriptManager;
import org.ywzj.vehicle.custom.serialize.GsonUtil;
import org.ywzj.vehicle.util.ResourceScanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@OnlyIn(Dist.CLIENT)
public class DisplayManager {

    public final Marker marker;
    private final String path;
    private final String defaultType;
    private Map<ResourceLocation, BaseDisplay> displayMap = Map.of();
    private final Map<ResourceLocation, List<BaseDisplay>> displayGroups = new ConcurrentHashMap<>();
    private final ScriptManager scriptManager;
    private final ScriptContextFactory scriptContextFactory;

    private record Pending(BaseDisplay display, Runnable bind) {}

    public DisplayManager(String path,
                         ScriptManager scriptManager,
                         ScriptContextFactory scriptContextFactory) {
        this(path, scriptManager, scriptContextFactory, "ywzj_vehicle:generic");
    }

    public DisplayManager(String path, ScriptManager scriptManager, ScriptContextFactory scriptContextFactory,
                          String defaultType) {
        this.path = path;
        this.defaultType = defaultType;
        this.marker = MarkerManager.getMarker("DisplayManager$" + path);
        this.scriptManager = scriptManager;
        this.scriptContextFactory = scriptContextFactory;
    }

    Map<ResourceLocation, JsonElement> prepare(ResourceManager manager) {
        return ResourceScanner.scanDirectory(manager, "display/" + path, GsonUtil.GSON);
    }

    Runnable prepareModels(Map<ResourceLocation, JsonElement> resources, ResourceManager manager, ModelBakery bakery) {
        List<Pending> pending = new ArrayList<>();
        for (var displayIdAndDataJson : resources.entrySet()) {
            try {
                var obj = GsonHelper.convertToJsonObject(displayIdAndDataJson.getValue(), "display");
                String type = GsonHelper.getAsString(obj, "type", defaultType);
                ResourceLocation typeId = ResourceLocation.tryParse(type);
                if (typeId == null) {
                    YwzjVehicle.LOGGER.warn(marker, "Failed to load display: {}, invalid type id {}", displayIdAndDataJson.getKey(), type);
                    continue;
                }

                var dataType = ModRegistries.VEHICLE_DISPLAY_TYPE_SUPPLIER.get().getValue(typeId);
                if (dataType == null) {
                    YwzjVehicle.LOGGER.warn(marker, "Failed to load display: {}, unknown type {}", displayIdAndDataJson.getKey(), typeId);
                    continue;
                }

                var display = dataType.parse(displayIdAndDataJson.getValue());
                if (display == null) {
                    YwzjVehicle.LOGGER.warn(marker, "Failed to parse display: {}", displayIdAndDataJson.getKey());
                    continue;
                }

                display.setDisplayId(displayIdAndDataJson.getKey());
                Runnable bind = display.prepareModels(bakery);
                if (display instanceof VehicleDisplay<?, ?> vehicleDisplay) {
                    vehicleDisplay.setUi(VehicleUi.load(obj.get("ui"), display.getDisplayId(), manager, scriptManager));
                    if (vehicleDisplay.getCabinDisplay() != null) {
                        Runnable body = bind;
                        Runnable cabin = vehicleDisplay.getCabinDisplay().prepareModels(bakery);
                        bind = () -> {
                            body.run();
                            cabin.run();
                        };
                    }
                } else if (display instanceof SightDisplay sight) {
                    sight.setUi(VehicleUi.load(obj.get("ui"), display.getDisplayId(), manager, scriptManager));
                }
                pending.add(new Pending(display, bind));
            } catch (Exception e) {
                YwzjVehicle.LOGGER.error(marker, "Failed to load display: {}", displayIdAndDataJson.getKey(), e);
            }
        }
        return () -> apply(pending);
    }

    private void apply(List<Pending> pending) {
        ImmutableMap.Builder<ResourceLocation, BaseDisplay> displayMapBuilder = ImmutableMap.builder();
        displayGroups.clear();
        for (Pending entry : pending) {
            BaseDisplay display = entry.display();
            try {
                entry.bind().run();
                if (display instanceof VehicleDisplay<?, ?> vehicleDisplay) {
                    vehicleDisplay.initializeAnimationController(scriptManager, scriptContextFactory);
                    if (vehicleDisplay.getCabinDisplay() != null) {
                        vehicleDisplay.getCabinDisplay().initializeAnimationController(scriptManager, scriptContextFactory);
                    }
                }
                displayMapBuilder.put(display.getDisplayId(), display);
                if (display.getDisplayGroup() != null) {
                    displayGroups.computeIfAbsent(display.getDisplayGroup(), k -> new ArrayList<>()).add(display);
                }
            } catch (Exception e) {
                YwzjVehicle.LOGGER.error(marker, "Failed to bind display: {}", display.getDisplayId(), e);
            }
        }
        displayMap = displayMapBuilder.build();
    }

    @UnmodifiableView
    public Map<ResourceLocation, BaseDisplay> getDisplayMap() {
        return displayMap;
    }

    public Map<ResourceLocation, List<BaseDisplay>> getDisplayGroups() {
        return displayGroups;
    }

}

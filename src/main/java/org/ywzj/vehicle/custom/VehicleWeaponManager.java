package org.ywzj.vehicle.custom;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.ModRegistries;
import org.ywzj.vehicle.api.custom.IVehicleWeaponManager;
import org.ywzj.vehicle.custom.serialize.GsonUtil;
import org.ywzj.vehicle.custom.serialize.IngredientSerializer;
import org.ywzj.vehicle.custom.weapon.VehicleWeaponIndex;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.ywzj.vehicle.util.ResourceScanner.scanDirectory;

@ParametersAreNonnullByDefault
public class VehicleWeaponManager extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> implements IVehicleWeaponManager {

    public static final Marker MARKER = MarkerManager.getMarker("VehicleWeaponTypeManager");
    private Map<Identifier, VehicleWeaponIndex<?, ?>> indexes = Map.of();
    private Map<Identifier, String> cache = Map.of();

    enum ClientCache implements IVehicleWeaponManager {

        INSTANCE;
        private Map<Identifier, VehicleWeaponIndex<?, ?>> indexes = Map.of();

        @Override
        public Map<Identifier, VehicleWeaponIndex<?, ?>> getIndexes() {
            return indexes;
        }

        @Override
        public Optional<VehicleWeaponIndex<?, ?>> getIndex(Identifier id) {
            return Optional.ofNullable(indexes.get(id));
        }

        public void fromNetwork(Map<Identifier, String> idAndData) {
            Map<Identifier, JsonElement> jsonMap = new HashMap<>();
            for (var entry : idAndData.entrySet()) {
                var element = GsonUtil.GSON.fromJson(entry.getValue(), JsonElement.class);
                if (element != null) {
                    jsonMap.put(entry.getKey(), element);
                }
            }
            indexes = parseIndexes(jsonMap);
        }

    }

    @NotNull
    @Override
    public Map<Identifier, JsonElement> prepare(ResourceManager manager, ProfilerFiller profiler) {
        var map = scanDirectory(manager, "weapons", GsonUtil.GSON);
        ImmutableMap.Builder<Identifier, String> builder = ImmutableMap.builder();
        for (var entry : map.entrySet()) {
            builder.put(entry.getKey(), entry.getValue().toString());
        }
        cache = builder.build();
        return map;
    }

    @Override
    public void apply(Map<Identifier, JsonElement> map, ResourceManager manager, ProfilerFiller profiler) {
        indexes = IngredientSerializer.withRegistries(getRegistryLookup(), () -> parseIndexes(map));
    }

    public static void fromNetwork(Map<Identifier, String> map) {
        ClientCache.INSTANCE.fromNetwork(map);
    }

    public Map<Identifier, VehicleWeaponIndex<?, ?>> getIndexes() {
        return indexes;
    }

    public Optional<VehicleWeaponIndex<?, ?>> getIndex(Identifier id) {
        return Optional.ofNullable(indexes.get(id));
    }

    public Map<Identifier, String> getCache() {
        return cache;
    }

    /**
     * 通用的武器数据解析方法，供apply和fromNetwork共用
     */
    private static Map<Identifier, VehicleWeaponIndex<?, ?>> parseIndexes(
            Map<Identifier, JsonElement> map
    ) {
        var registry = ModRegistries.VEHICLE_WEAPON_TYPE;
        if (registry == null) {
            YwzjVehicle.LOGGER.error(MARKER, "Failed to load vehicle weapon data: registry is null. Is the game in a broken state?");
            return Map.of();
        }

        ImmutableMap.Builder<Identifier, VehicleWeaponIndex<?, ?>> builder = ImmutableMap.builder();
        for (var weaponIdAndWeaponDataJson : map.entrySet()) {
            try {
                if (!weaponIdAndWeaponDataJson.getValue().isJsonObject()) {
                    YwzjVehicle.LOGGER.error(MARKER, "Failed to load vehicle weapon data {}: Not a Json Object", weaponIdAndWeaponDataJson.getKey());
                    continue;
                }

                Identifier weaponId = weaponIdAndWeaponDataJson.getKey();
                JsonObject weaponData = weaponIdAndWeaponDataJson.getValue().getAsJsonObject();
                String rawType = GsonHelper.getAsString(weaponData, "type");
                if (!rawType.contains(":")) {
                    rawType = YwzjVehicle.MOD_ID + ":" + rawType;
                }
                var typeId = Identifier.tryParse(rawType);
                if (typeId == null) {
                    YwzjVehicle.LOGGER.error(MARKER, "Failed to load vehicle weapon data {}: invalid weapon type weaponId: {}", weaponId, rawType);
                    continue;
                }
                var weaponType = registry.getValue(typeId);
                if (weaponType != null) {
                    var index = weaponType.parseAndLoad(weaponId, weaponData);
                    if (index != null) {
                        if (index.data().getWeaponId() == null) {
                            index.data().setWeaponId(weaponId);
                        }
                        builder.put(weaponId, index);
                    }
                } else {
                    YwzjVehicle.LOGGER.error(MARKER, "Failed to load vehicle weapon data {}: unknown weapon type: {}", weaponId, typeId);
                }
            } catch (Exception e) {
                YwzjVehicle.LOGGER.error(MARKER, "Error loading vehicle weapon data {}", weaponIdAndWeaponDataJson.getKey(), e);
            }
        }
        return builder.build();
    }

}

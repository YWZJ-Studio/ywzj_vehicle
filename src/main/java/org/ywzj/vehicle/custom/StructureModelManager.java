package org.ywzj.vehicle.custom;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.api.custom.IStructureModelManager;
import org.ywzj.vehicle.custom.serialize.GsonUtil;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.ywzj.vehicle.util.ResourceScanner.scanDirectory;

@ParametersAreNonnullByDefault
public class StructureModelManager extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> implements IStructureModelManager {

    private final FileToIdConverter filetoidconverter = new FileToIdConverter("models/bedrock", ".structure.json");
    private Map<Identifier, BedrockModel> structureModels = Map.of();
    private Map<Identifier, String> cache = Map.of();

    enum ClientCache implements IStructureModelManager {

        INSTANCE;
        private Map<Identifier, BedrockModel> indexes = Map.of();

        @Override
        public Optional<BedrockModel> getStructureModel(Identifier id) {
            return Optional.ofNullable(indexes.get(id));
        }

        @Override
        public Map<Identifier, BedrockModel> getStructureModels() {
            return indexes;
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
    public Map<Identifier, JsonElement> prepare(ResourceManager manager, ProfilerFiller pProfiler) {
        var map = scanDirectory(manager, filetoidconverter, GsonUtil.GSON);
        ImmutableMap.Builder<Identifier, String> builder = ImmutableMap.builder();
        for (var entry : map.entrySet()) {
            builder.put(entry.getKey(), entry.getValue().toString());
        }
        cache = builder.build();
        return map;
    }

    @Override
    public void apply(Map<Identifier, JsonElement> map, ResourceManager pResourceManager, ProfilerFiller pProfiler) {
        structureModels = parseIndexes(map);
    }

    public static void fromNetwork(Map<Identifier, String> map) {
        ClientCache.INSTANCE.fromNetwork(map);
    }

    @Override
    public Map<Identifier, BedrockModel> getStructureModels() {
        return structureModels;
    }

    @Override
    public Optional<BedrockModel> getStructureModel(Identifier location) {
        return Optional.ofNullable(structureModels.get(location));
    }

    public Map<Identifier, String> getCache() {
        return cache;
    }

    private static Map<Identifier, BedrockModel> parseIndexes(Map<Identifier, JsonElement> jsonMap) {
        ImmutableMap.Builder<Identifier, BedrockModel> builder = ImmutableMap.builder();
        for (var entry : jsonMap.entrySet()) {
            try {
                var pojo = GsonUtil.GSON.fromJson(entry.getValue(), BedrockModelPOJO.class);
                BedrockModel model = new BedrockModel(pojo);
                builder.put(entry.getKey(), model);
            } catch (Exception e) {
                YwzjVehicle.LOGGER.error("Failed to load structure model: {}", entry.getKey(), e);
            }
        }
        return builder.build();
    }

}

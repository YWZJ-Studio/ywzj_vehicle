package org.ywzj.vehicle.custom;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockAnimationFile;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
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
public class StructureModelManager extends SimplePreparableReloadListener<StructureModelManager.Resources> implements IStructureModelManager {

    private final FileToIdConverter filetoidconverter = new FileToIdConverter("models/bedrock", ".structure.json");
    private Map<ResourceLocation, BedrockModel> structureModels = Map.of();
    private Map<ResourceLocation, BedrockAnimationFile> structureAnimations = Map.of();
    private Map<ResourceLocation, String> modelCache = Map.of();
    private Map<ResourceLocation, String> animationCache = Map.of();

    public record Resources(Map<ResourceLocation, JsonElement> models, Map<ResourceLocation, JsonElement> animations) {}

    enum ClientCache implements IStructureModelManager {

        INSTANCE;
        private Map<ResourceLocation, BedrockModel> indexes = Map.of();
        private Map<ResourceLocation, BedrockAnimationFile> animations = Map.of();

        @Override
        public Optional<BedrockModel> getStructureModel(ResourceLocation id) {
            return Optional.ofNullable(indexes.get(id));
        }

        @Override
        public Map<ResourceLocation, BedrockModel> getStructureModels() {
            return indexes;
        }

        @Override
        public Optional<BedrockAnimationFile> getStructureAnimation(ResourceLocation location) {
            return Optional.ofNullable(animations.get(location));
        }

        public void fromNetwork(Map<ResourceLocation, String> models, Map<ResourceLocation, String> animations) {
            indexes = parseIndexes(readJson(models));
            this.animations = parseAnimations(readJson(animations));
        }

        private static Map<ResourceLocation, JsonElement> readJson(Map<ResourceLocation, String> idAndData) {
            Map<ResourceLocation, JsonElement> jsonMap = new HashMap<>();
            for (var entry : idAndData.entrySet()) {
                var element = GsonUtil.GSON.fromJson(entry.getValue(), JsonElement.class);
                if (element != null) {
                    jsonMap.put(entry.getKey(), element);
                }
            }
            return jsonMap;
        }

    }

    @NotNull
    @Override
    public Resources prepare(ResourceManager manager, ProfilerFiller pProfiler) {
        var models = scanDirectory(manager, filetoidconverter, GsonUtil.GSON);
        var animations = scanDirectory(manager, "animations/bedrock", GsonUtil.GSON);
        return new Resources(models, animations);
    }

    private static Map<ResourceLocation, String> buildCache(Map<ResourceLocation, JsonElement> map) {
        ImmutableMap.Builder<ResourceLocation, String> builder = ImmutableMap.builder();
        for (var entry : map.entrySet()) {
            builder.put(entry.getKey(), entry.getValue().toString());
        }
        return builder.build();
    }

    @Override
    public void apply(Resources resources, ResourceManager pResourceManager, ProfilerFiller pProfiler) {
        structureModels = parseIndexes(resources.models());
        structureAnimations = parseAnimations(resources.animations());
        modelCache = buildCache(resources.models());
        animationCache = buildCache(resources.animations());
    }

    public static void fromNetwork(Map<ResourceLocation, String> models, Map<ResourceLocation, String> animations) {
        ClientCache.INSTANCE.fromNetwork(models, animations);
    }

    @Override
    public Map<ResourceLocation, BedrockModel> getStructureModels() {
        return structureModels;
    }

    @Override
    public Optional<BedrockModel> getStructureModel(ResourceLocation location) {
        return Optional.ofNullable(structureModels.get(location));
    }

    @Override
    public Optional<BedrockAnimationFile> getStructureAnimation(ResourceLocation location) {
        return Optional.ofNullable(structureAnimations.get(location));
    }

    public Map<ResourceLocation, String> getModelCache() {
        return modelCache;
    }

    public Map<ResourceLocation, String> getAnimationCache() {
        return animationCache;
    }

    private static Map<ResourceLocation, BedrockAnimationFile> parseAnimations(Map<ResourceLocation, JsonElement> jsonMap) {
        ImmutableMap.Builder<ResourceLocation, BedrockAnimationFile> builder = ImmutableMap.builder();
        for (var entry : jsonMap.entrySet()) {
            try {
                builder.put(entry.getKey(), GsonUtil.GSON.fromJson(entry.getValue(), BedrockAnimationFile.class));
            } catch (Exception e) {
                YwzjVehicle.LOGGER.error("Failed to load structure animation: {}", entry.getKey(), e);
            }
        }
        return builder.build();
    }

    private static Map<ResourceLocation, BedrockModel> parseIndexes(Map<ResourceLocation, JsonElement> jsonMap) {
        ImmutableMap.Builder<ResourceLocation, BedrockModel> builder = ImmutableMap.builder();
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

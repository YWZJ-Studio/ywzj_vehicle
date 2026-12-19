package org.ywzj.vehicle.client.resource;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockAnimationFile;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnmodifiableView;
import org.mozillaa.javascript.Script;
import org.ywzj.vehicle.api.scripts.ScriptContextFactory;
import org.ywzj.vehicle.client.resource.animation.AnimationControllerDefinition;
import org.ywzj.vehicle.client.resource.vehicle.AmmoDisplay;
import org.ywzj.vehicle.client.resource.vehicle.BaseDisplay;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.custom.ScriptManager;
import org.ywzj.vehicle.custom.serialize.GsonUtil;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;
import java.util.function.Consumer;

public enum ClientAssetsManager {

    INSTANCE;
    private JsonDataManager<BedrockModelPOJO> models;
    private JsonDataManager<BedrockAnimationFile> animations;
    private AnimationControllerDefinitionManager animationControllerDefinitionManager;
    private DisplayManager vehicleDisplayManager;
    private DisplayManager weaponDisplayManager;
    private DisplayManager sightDisplayManager;
    private DisplayManager decorationDisplayManager;
    private ScriptManager scriptManager;
    private InternalAssets internalAssets;

    public void registerListeners(Consumer<PreparableReloadListener> consumer) {
        models = new JsonDataManager<>(BedrockModelPOJO.class, GsonUtil.GSON, "models/bedrock", "BedrockModelPojo");
        animations = new JsonDataManager<>(BedrockAnimationFile.class, GsonUtil.GSON, "animations/bedrock", "BedrockAnimationPojo");
        animationControllerDefinitionManager = new AnimationControllerDefinitionManager();
        scriptManager = new ScriptManager();

        // 具有模型、贴图、音效、动画的各类抽象实例
        vehicleDisplayManager = new DisplayManager("vehicle", scriptManager, ScriptContextFactory.get());
        weaponDisplayManager = new DisplayManager("weapon", scriptManager, ScriptContextFactory.get(), "ywzj_vehicle:weapon");
        sightDisplayManager = new DisplayManager("sight", scriptManager, ScriptContextFactory.get(), "ywzj_vehicle:sight");
        decorationDisplayManager = new DisplayManager("decoration", scriptManager, ScriptContextFactory.get());

        internalAssets = new InternalAssets();

        consumer.accept(models);
        consumer.accept(animations);
        consumer.accept(animationControllerDefinitionManager);
        consumer.accept(scriptManager);
        consumer.accept(vehicleDisplayManager);
        consumer.accept(weaponDisplayManager);
        consumer.accept(sightDisplayManager);
        consumer.accept(decorationDisplayManager);
        consumer.accept(internalAssets);

        // 完成加载后清理临时数据
        consumer.accept(new SimplePreparableReloadListener<Void>() {
            @Override
            @ParametersAreNonnullByDefault
            protected @NotNull Void prepare(ResourceManager pResourceManager, ProfilerFiller pProfiler) {
                return null;
            }

            @Override
            @ParametersAreNonnullByDefault
            protected void apply(Void pObject, ResourceManager pResourceManager, ProfilerFiller pProfiler) {
                models.clearData();
                animations.clearData();
            }
        });
    }

    @OnlyIn(Dist.CLIENT)
    public void reload(ResourceManager resourceManager) {
        models.apply(models.prepare(resourceManager, null), null, null);
        animations.apply(animations.prepare(resourceManager, null), null, null);
        animationControllerDefinitionManager.apply(animationControllerDefinitionManager.prepare(resourceManager, null), null, null);
        scriptManager.apply(scriptManager.prepare(resourceManager, null), null, null);
        var textures = new LinkedHashSet<ResourceLocation>();
        for (var manager : List.of(vehicleDisplayManager, weaponDisplayManager, sightDisplayManager, decorationDisplayManager)) {
            manager.apply(manager.prepare(resourceManager, null), resourceManager, null);
            for (BaseDisplay display : manager.getDisplayMap().values()) {
                if (display.getTexture() != null) {
                    textures.add(display.getTexture());
                }
                if (display.getSlotTexture() != null) {
                    textures.add(display.getSlotTexture());
                }
            }
        }
        var textureManager = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation texture : textures) {
            textureManager.register(texture, new SimpleTexture(texture));
        }
    }

    @UnmodifiableView
    @Nullable
    public Map<ResourceLocation, BedrockModelPOJO> getModels() {
        return models != null ? models.getAllData() : null;
    }

    @NotNull
    public Optional<BedrockModelPOJO> getModel(ResourceLocation id) {
        if (id == null || models == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(models.getAllData().get(id));
    }

    @UnmodifiableView
    @Nullable
    public Map<ResourceLocation, BedrockAnimationFile> getAnimations() {
        return animations != null ? animations.getAllData() : null;
    }

    @NotNull
    public Optional<BedrockAnimationFile> getAnimation(ResourceLocation id) {
        if (animations == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(animations.getAllData().get(id));
    }

    @UnmodifiableView
    @Nullable
    public Map<ResourceLocation, BaseDisplay> getVehicleDisplays() {
        return vehicleDisplayManager != null ? vehicleDisplayManager.getDisplayMap() : null;
    }

    @NotNull
    public List<BaseDisplay> getVariableDisplay(ResourceLocation displayGroup) {
        return vehicleDisplayManager == null ? List.of() : vehicleDisplayManager.getDisplayGroups().getOrDefault(displayGroup, List.of());
    }

    @NotNull
    public Optional<VehicleDisplay<?, ?>> getVehicleDisplay(ResourceLocation id) {
        if (vehicleDisplayManager == null) {
            return Optional.empty();
        }
        BaseDisplay display = vehicleDisplayManager.getDisplayMap().get(id);
        return display instanceof VehicleDisplay<?, ?> vehicleDisplay
                ? Optional.of(vehicleDisplay)
                : Optional.empty();
    }

    @NotNull
    public Optional<AmmoDisplay> getWeaponDisplay(ResourceLocation id) {
        if (id == null || weaponDisplayManager == null) {
            return Optional.empty();
        }
        var display = weaponDisplayManager.getDisplayMap().get(id);
        return display instanceof AmmoDisplay ammoDisplay
                ? Optional.of(ammoDisplay)
                : Optional.empty();
    }

    public Optional<SightDisplay> getSightDisplay(ResourceLocation id) {
        if (id == null || sightDisplayManager == null) {
            return Optional.empty();
        }
        var display = sightDisplayManager.getDisplayMap().get(id);
        return display instanceof SightDisplay sight
                ? Optional.of(sight)
                : Optional.empty();
    }

    @NotNull
    public Optional<BaseDisplay> getDecorationDisplay(ResourceLocation id) {
        if (decorationDisplayManager == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(decorationDisplayManager.getDisplayMap().get(id));
    }

    @NotNull
    public List<BaseDisplay> getDecorationDisplays() {
        if (decorationDisplayManager == null) {
            return List.of();
        }
        return new ArrayList<>(decorationDisplayManager.getDisplayMap().values());
    }

    public Optional<AnimationControllerDefinition> getAnimationControllerDefinition(ResourceLocation id) {
        if (animationControllerDefinitionManager == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(animationControllerDefinitionManager.getData(id));
    }

    public ScriptManager getScriptManager() {
        return scriptManager;
    }

    public Optional<Script> getScript(ResourceLocation script) {
        return scriptManager.getScript(script);
    }

    public InternalAssets getInternalAssets() {
        return internalAssets;
    }

}

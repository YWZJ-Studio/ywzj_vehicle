package org.ywzj.vehicle.client.resource;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockAnimationFile;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.google.gson.JsonElement;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnmodifiableView;
import org.mozillaa.javascript.Script;
import org.ywzj.vehicle.api.scripts.ScriptContextFactory;
import org.ywzj.vehicle.client.gui.custom.VehicleUiRenderer;
import org.ywzj.vehicle.client.resource.animation.AnimationControllerDefinition;
import org.ywzj.vehicle.client.resource.vehicle.*;
import org.ywzj.vehicle.custom.ScriptManager;
import org.ywzj.vehicle.custom.serialize.GsonUtil;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

public enum ClientAssetsManager {

    INSTANCE;
    private CompletableFuture<Void> applying = CompletableFuture.completedFuture(null);
    private JsonDataManager<BedrockAnimationFile> animations;
    private AnimationControllerDefinitionManager animationControllerDefinitionManager;
    private DisplayManager vehicleDisplayManager;
    private DisplayManager weaponDisplayManager;
    private DisplayManager sightDisplayManager;
    private DisplayManager decorationDisplayManager;
    private ScriptManager scriptManager;
    private InternalAssets internalAssets;

    private record Prepared(Map<ResourceLocation, BedrockAnimationFile> animations,
                            Map<ResourceLocation, AnimationControllerDefinition> controllers,
                            Map<ResourceLocation, Script> scripts,
                            Map<DisplayManager, Map<ResourceLocation, JsonElement>> displays) {}

    public void registerListeners(Consumer<PreparableReloadListener> consumer) {
        animations = new JsonDataManager<>(BedrockAnimationFile.class, GsonUtil.GSON, "animations/bedrock", "BedrockAnimationPojo");
        animationControllerDefinitionManager = new AnimationControllerDefinitionManager();
        scriptManager = new ScriptManager();

        // 具有模型、贴图、音效、动画的各类抽象实例
        vehicleDisplayManager = new DisplayManager("vehicle", scriptManager, ScriptContextFactory.get());
        weaponDisplayManager = new DisplayManager("weapon", scriptManager, ScriptContextFactory.get(), "ywzj_vehicle:weapon");
        sightDisplayManager = new DisplayManager("sight", scriptManager, ScriptContextFactory.get(), "ywzj_vehicle:sight");
        decorationDisplayManager = new DisplayManager("decoration", scriptManager, ScriptContextFactory.get());

        internalAssets = new InternalAssets();

        consumer.accept((barrier, resources, preparationProfiler, reloadProfiler, background, client) ->
                prepare(resources, background).thenCompose(barrier::wait)
                        .thenComposeAsync(data -> apply(resources, data, client), client));
    }

    private List<DisplayManager> displayManagers() {
        return List.of(vehicleDisplayManager, weaponDisplayManager, sightDisplayManager, decorationDisplayManager);
    }

    private CompletableFuture<Prepared> prepare(ResourceManager resources, Executor background) {
        var profiler = InactiveProfiler.INSTANCE;
        var clips = CompletableFuture.supplyAsync(() -> animations.prepare(resources, profiler), background);
        var controllers = CompletableFuture.supplyAsync(() -> animationControllerDefinitionManager.prepare(resources, profiler), background);
        var scripts = CompletableFuture.supplyAsync(() -> scriptManager.prepare(resources, profiler), background);
        var displays = CompletableFuture.supplyAsync(() -> {
            Map<DisplayManager, Map<ResourceLocation, JsonElement>> data = new LinkedHashMap<>();
            for (var manager : displayManagers()) {
                data.put(manager, manager.prepare(resources));
            }
            return data;
        }, background);
        return CompletableFuture.allOf(clips, controllers, scripts, displays)
                .thenApply(ignored -> new Prepared(clips.join(), controllers.join(), scripts.join(), displays.join()));
    }

    private CompletableFuture<Void> apply(ResourceManager resources, Prepared data, Executor client) {
        applying = applying.handle((ignored, failure) -> null)
                .thenComposeAsync(ignored -> bake(resources, data, client), client)
                .whenCompleteAsync((ignored, failure) -> animations.clearData(), client);
        return applying;
    }

    private CompletableFuture<Void> bake(ResourceManager resources, Prepared data, Executor client) {
        var profiler = InactiveProfiler.INSTANCE;
        animations.apply(data.animations(), resources, profiler);
        animationControllerDefinitionManager.apply(data.controllers(), resources, profiler);
        scriptManager.apply(data.scripts(), resources, profiler);

        var bakery = new ModelBakery(resources);
        List<Runnable> bindings = new ArrayList<>();
        bindings.add(internalAssets.prepareModels(bakery, resources));
        data.displays().forEach((manager, json) -> bindings.add(manager.prepareModels(json, resources, bakery)));
        bindings.add(() -> {
            List<VehicleUi> pages = new ArrayList<>();
            for (BaseDisplay display : vehicleDisplayManager.getDisplayMap().values()) {
                if (display instanceof VehicleDisplay<?, ?> vehicle) {
                    pages.addAll(vehicle.getUi());
                }
            }
            for (BaseDisplay display : sightDisplayManager.getDisplayMap().values()) {
                if (display instanceof SightDisplay sight) {
                    pages.add(sight.getUi());
                }
            }
            VehicleUiRenderer.preload(pages);
        });

        return bakery.completion().thenRunAsync(() -> bindings.forEach(Runnable::run), client);
    }

    @OnlyIn(Dist.CLIENT)
    public CompletableFuture<Void> reload(ResourceManager resources) {
        var client = Minecraft.getInstance();
        return prepare(resources, Util.backgroundExecutor())
                .thenComposeAsync(data -> apply(resources, data, client), client)
                .thenRunAsync(this::reloadTextures, client);
    }

    private void reloadTextures() {
        var textures = new LinkedHashSet<ResourceLocation>();
        for (var manager : displayManagers()) {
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

    /**
     * 异步读取原始模型
     */
    @OnlyIn(Dist.CLIENT)
    public CompletableFuture<BedrockModelPOJO> loadModel(ResourceLocation modelPath) {
        return loadModel(modelPath, Function.identity());
    }

    /**
     * 在模型加载线程中读取并转换原始模型
     */
    @OnlyIn(Dist.CLIENT)
    public <T> CompletableFuture<T> loadModel(ResourceLocation modelPath, Function<BedrockModelPOJO, T> mapper) {
        return ModelBakery.loadModel(Minecraft.getInstance().getResourceManager(), modelPath, mapper);
    }

    @UnmodifiableView
    @Nullable
    public Map<ResourceLocation, BedrockAnimationFile> getAnimations() {
        return animations != null ? animations.getAllData() : null;
    }

    @NotNull
    public Optional<BedrockAnimationFile> getAnimation(ResourceLocation id) {
        if (id == null || animations == null) {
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

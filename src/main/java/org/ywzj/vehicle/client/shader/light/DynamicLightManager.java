package org.ywzj.vehicle.client.shader.light;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.ywzj.vehicle.api.client.light.DynamicLight;
import org.ywzj.vehicle.api.event.GatherDynamicLightsEvent;
import org.ywzj.vehicle.client.render.entity.weapon.BulletEntityRenderer;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.AmmoDisplay;
import org.ywzj.vehicle.client.shader.ModShaders;
import org.ywzj.vehicle.client.shader.ThermalHandler;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.entity.weapon.BulletEntity;

import java.util.ArrayDeque;
import java.util.Deque;

@Mod.EventBusSubscriber(value = Dist.CLIENT)
public final class DynamicLightManager {

    private static final int MAX_FLASHES = 128;
    // 光源半径最大为 64 格，超出半径 96 格后亮度衰减至零。
    private static final int MAX_AMMO_DISTANCE = 96 + 64;
    static final int[] INWARD_FACES = {
            0, 1, 3, 2,   4, 6, 7, 5,
            0, 2, 6, 4,   1, 5, 7, 3,
            0, 4, 5, 1,   2, 3, 7, 6
    };
    private static final Matrix4f WORLD_TO_CLIP = new Matrix4f();
    private static final Deque<Flash> FLASHES = new ArrayDeque<>();
    private static TextureTarget depthCopy;
    private static boolean haveView;

    private record Flash(DynamicLight light, long start, float duration) {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            // Forge 1.20.1 在 AFTER_LEVEL 阶段传入的是投影矩阵栈。
            WORLD_TO_CLIP.set(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
            haveView = true;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && haveView) {
            haveView = false;
            renderLights(event);
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            Minecraft.getInstance().execute(() -> {
                haveView = false;
                FLASHES.clear();
                if (depthCopy != null) {
                    depthCopy.destroyBuffers();
                    depthCopy = null;
                }
            });
        }
    }

    /** 仅在客户端线程调用，持续时间按游戏刻计算，世界暂停时停止计时。 */
    public static void emit(DynamicLight light, float duration) {
        var level = Minecraft.getInstance().level;
        if (level == null || !light.isValid() || !(duration > 0) || !Float.isFinite(duration)) return;
        if (FLASHES.size() == MAX_FLASHES) FLASHES.removeFirst();
        FLASHES.addLast(new Flash(light, level.getGameTime(), duration));
    }

    public static void flash(Vec3 position, float scale) {
        float strength = Mth.clamp(scale, 0.35f, 2.5f);
        emit(DynamicLight.point(position, new Vec3(1, 0.52, 0.16), 3 + strength * 2, 0.24f * strength), 2 + strength);
    }

    public static void explosionFlash(Vec3 position, float radius) {
        if (!Float.isFinite(radius) || radius <= 0) return;
        float scale = Mth.sqrt(Math.min(radius, 64));
        float range = Math.min(64, 6 + 2 * radius);
        // 抬高光源，让地面朝向光源。
        Vec3 center = position.add(0, Math.min(4, range * 0.1), 0);
        emit(DynamicLight.point(center, new Vec3(1, 0.62, 0.24), range, 0.5f + 0.16f * scale), 3 + 2 * scale);
    }

    private static void renderLights(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null) return;
        float partialTick = event.getPartialTick();
        long tick = level.getGameTime();
        FLASHES.removeIf(flash -> tick - flash.start >= flash.duration);
        RenderTarget target = mc.getMainRenderTarget();
        if (ThermalHandler.isActive() || target.getDepthTextureId() <= 0) return;

        Vec3 camera = event.getCamera().getPosition();
        float sky = (level.getSkyDarken(partialTick) - 0.2f) / 0.8f;
        VehicleLightRenderer vehicles = new VehicleLightRenderer();
        EffectLightBatch effects = new EffectLightBatch(camera, WORLD_TO_CLIP);
        for (Flash flash : FLASHES) {
            float age = Math.max(0, tick - flash.start + partialTick);
            float remaining = Math.max(0, 1 - age / flash.duration);
            effects.add(flash.light, remaining * remaining);
        }

        // 屏幕外的光源仍可能照亮视野内的物体。
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof AbstractVehicle vehicle) {
                vehicles.collect(vehicle, camera, partialTick, WORLD_TO_CLIP, sky, effects);
            } else if (entity instanceof AmmoEntity ammo && !ammo.isInvisible() && !ammo.isRemoved()
                    && ammo.distanceToSqr(camera) < MAX_AMMO_DISTANCE * MAX_AMMO_DISTANCE) {
                collectAmmoLight(effects, ammo, partialTick);
            }
        }

        MinecraftForge.EVENT_BUS.post(new GatherDynamicLightsEvent(camera, partialTick, light -> effects.add(light, 1)));
        ShaderInstance lampShader = ModShaders.getVehicleLightShader();
        ShaderInstance effectShader = ModShaders.getEffectLightShader();
        boolean lampsVisible = lampShader != null && !vehicles.isEmpty();
        boolean effectsVisible = effectShader != null && !effects.isEmpty();
        if (!lampsVisible && !effectsVisible) return;
        int previousTexture = RenderSystem.getShaderTexture(0);
        ShaderInstance previousShader = RenderSystem.getShader();
        try {
            begin(target);
            if (lampsVisible) {
                RenderSystem.setShader(() -> lampShader);
                vehicles.render(lampShader, camera);
            }
            if (effectsVisible) {
                RenderSystem.setShader(() -> effectShader);
                effects.render(effectShader);
            }
        } finally {
            RenderSystem.setShaderTexture(0, previousTexture);
            RenderSystem.setShader(() -> previousShader);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void collectAmmoLight(EffectLightBatch effects, AmmoEntity ammo, float partialTick) {
        var display = ClientAssetsManager.INSTANCE.getWeaponDisplay(ammo.getWeaponId()).orElse(null);
        var light = display instanceof AmmoDisplay ammoDisplay ? ammoDisplay.getLight() : AmmoDisplay.DEFAULT_LIGHT;
        if (!light.enabled()) return;

        if (ammo instanceof BulletEntity bullet) {
            var trail = BulletEntityRenderer.trail(bullet, partialTick);
            if (trail != null) {
                effects.add(trail.light(light), 1);
                return;
            }
        }
        effects.add(DynamicLight.point(ammo.getPosition(partialTick), light.color(), light.radius(), light.intensity()), 1);
    }

    private static void begin(RenderTarget target) {
        // 复制深度纹理，避免同时读写同一帧缓冲的深度附件。
        if (depthCopy == null || depthCopy.isStencilEnabled() != target.isStencilEnabled()) {
            if (depthCopy != null) depthCopy.destroyBuffers();
            depthCopy = new TextureTarget(target.width, target.height, true, Minecraft.ON_OSX);
            if (target.isStencilEnabled()) depthCopy.enableStencil();
        } else if (depthCopy.width != target.width || depthCopy.height != target.height) {
            depthCopy.resize(target.width, target.height, Minecraft.ON_OSX);
        }
        depthCopy.copyDepthFrom(target);
        target.bindWrite(true);
        RenderSystem.setShaderTexture(0, depthCopy.getDepthTextureId());
        RenderSystem.enableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
    }

}

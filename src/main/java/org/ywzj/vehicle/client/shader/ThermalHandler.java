package org.ywzj.vehicle.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.context.ContextKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector4f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.client.particle.MissileTrailParticle;
import org.ywzj.vehicle.client.particle.SmokeCloudParticle;
import org.ywzj.vehicle.client.render.RenderScene;
import org.ywzj.vehicle.mixin.client.ParticleEngineAccessor;
import org.ywzj.vehicle.mixin.client.ParticleGroupAccessor;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

@EventBusSubscriber(value = Dist.CLIENT)
public class ThermalHandler implements ResourceManagerReloadListener {

    private static final ContextKey<Effects> EFFECTS = new ContextKey<>(YwzjVehicle.modLocation("effects"));
    private static final double THERMAL_RANGE_SQ = 512 * 512;
    private static final VehiclePostProcessor PROCESSOR = new VehiclePostProcessor();
    private static TextureTarget thermalBuffer;
    private static boolean active;

    public static void setActive(boolean active) {
        ThermalHandler.active = active;
    }

    public static boolean isActive() {
        return active;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        PROCESSOR.close();
        if (thermalBuffer != null) {
            thermalBuffer.destroyBuffers();
            thermalBuffer = null;
        }
    }

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() != null || (!active && !CrtHandler.isActive() && !OverloadHandler.isActive())) return;
        List<EntityRenderState> entities = new ArrayList<>();
        QuadParticleRenderState particles = new QuadParticleRenderState();
        if (active) {
            var camera = event.getCamera();
            var cameraPos = camera.position();
            var dispatcher = minecraft.getEntityRenderDispatcher();
            float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            for (var entity : event.getLevel().entitiesForRendering()) {
                if (entity.distanceToSqr(cameraPos) > THERMAL_RANGE_SQ) continue;
                if (dispatcher.shouldRender(entity, event.getFrustum(), cameraPos.x, cameraPos.y, cameraPos.z, partialTick)
                        || entity.hasIndirectPassenger(minecraft.player)) {
                    var state = RenderScene.entityState(entity, partialTick, 15728880);
                    state.lightCoords = 15728880;
                    state.shadowPieces.clear();
                    state.nameTag = null;
                    entities.add(state);
                }
            }
            var group = ((ParticleEngineAccessor) minecraft.particleEngine).getParticles().get(ParticleRenderType.SINGLE_QUADS);
            if (group != null) {
                for (var particle : ((ParticleGroupAccessor) group).getParticles()) {
                    if (!(particle instanceof SmokeCloudParticle || particle instanceof MissileTrailParticle) || !particle.isAlive()) continue;
                    if (particle.getBoundingBox().getCenter().distanceToSqr(cameraPos) > THERMAL_RANGE_SQ
                            || !event.getFrustum().isVisible(particle.getBoundingBox())) continue;
                    ((SingleQuadParticle) particle).extract(particles, camera, partialTick);
                }
            }
        }
        float progress = 0;
        int type = 0;
        if (OverloadHandler.isActive()) {
            float stamina = LocalVehiclePlayer.instance.stamina;
            float multiplier = AllConfigs.common.overloadCapacityMultiplier.get().floatValue();
            float positiveStart = 100 - 30 * multiplier;
            float negativeStart = 100 + 10 * multiplier;
            if (stamina < positiveStart) {
                progress = (positiveStart - stamina) / (70 * multiplier);
                type = 2;
            } else if (stamina > negativeStart) {
                progress = (stamina - negativeStart) / (50 * multiplier);
                type = 1;
            }
        }
        event.getRenderState().setRenderData(EFFECTS, new Effects(active, CrtHandler.isActive(), OverloadHandler.isActive(),
                (System.currentTimeMillis() % 100000) / 1000f, progress, type, List.copyOf(entities), particles));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent.AfterLevel event) {
        Effects effects = event.getLevelRenderState().getRenderData(EFFECTS);
        if (effects == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        if (effects.thermal) {
            if (thermalBuffer == null || thermalBuffer.width != main.width || thermalBuffer.height != main.height) {
                if (thermalBuffer != null) thermalBuffer.destroyBuffers();
                thermalBuffer = new TextureTarget("Vehicle thermal", main.width, main.height,
                        main.getColorTexture().getFormat(), main.getDepthTexture().getFormat());
            }
            // 复用主场景深度，保持墙体遮挡；烟雾和实体使用同一热源缓冲。
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.clearColorAndDepthTextures(thermalBuffer.getColorTexture(), new Vector4f(0, 0, 0, 0), thermalBuffer.getDepthTexture(), 0);
            thermalBuffer.copyDepthFrom(main);
            var camera = event.getLevelRenderState().cameraRenderState;
            var storage = new SubmitNodeStorage();
            var pose = new PoseStack();
            var modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix();
            try {
                modelView.mul(event.getModelViewMatrix());
                for (var entity : effects.entities) {
                    minecraft.getEntityRenderDispatcher().submit(entity, camera, entity.x - camera.pos.x,
                            entity.y - camera.pos.y, entity.z - camera.pos.z, pose, storage);
                }
                effects.particles.submit(storage, camera);
                try (var frame = minecraft.gameRenderer.featureRenderDispatcher().prepareFrame(storage);
                     var pass = encoder.createRenderPass(() -> "Vehicle thermal sources", thermalBuffer.getColorTextureView(),
                             Optional.empty(), thermalBuffer.getDepthTextureView(), OptionalDouble.empty())) {
                    RenderSystem.bindDefaultUniforms(pass);
                    FeatureRenderDispatcher.renderAllFeatures(pass, frame);
                }
            } finally {
                modelView.popMatrix();
            }
        }
        if (effects.crt) PROCESSOR.process(main, ModShaders.CRT, null, effects.time, 0, 0);
        if (effects.thermal) PROCESSOR.process(main, ModShaders.THERMAL, thermalBuffer, effects.time, 0, 0);
        if (effects.overload) PROCESSOR.process(main, ModShaders.OVERLOAD, null, effects.time, effects.progress, effects.type);
    }

    private record Effects(boolean thermal, boolean crt, boolean overload, float time, float progress, int type,
                           List<EntityRenderState> entities, QuadParticleRenderState particles) {}

}

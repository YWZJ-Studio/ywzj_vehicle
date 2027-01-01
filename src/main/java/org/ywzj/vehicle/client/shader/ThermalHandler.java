package org.ywzj.vehicle.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.particle.*;
import org.ywzj.vehicle.mixin.client.ParticleEngineAccessor;

import java.util.List;

@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ThermalHandler implements ResourceManagerReloadListener {

    private static final ResourceLocation THERMAL_EFFECT = YwzjVehicle.resourceLocation("ywzj_vehicle:shaders/post/thermal.json");
    private static boolean isActive = false;
    private static PostChain thermalChain;
    private static int lastWidth = 0;
    private static int lastHeight = 0;
    private static boolean seeThroughWalls = false;
    private static final double THERMAL_RANGE = 512;
    private static final double THERMAL_RANGE_SQ = THERMAL_RANGE * THERMAL_RANGE;
    private static final List<ParticleRenderType> THERMAL_PARTICLE_TYPES = List.of(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT, RocketPropulsionSmokeParticle.RENDER_TYPE);

    public static void setActive(boolean active) {
        if (isActive != active) {
            isActive = active;
            if (!active) {
                cleanup();
            }
        }
    }

    private static void cleanup() {
        if (thermalChain != null) {
            thermalChain.close();
            thermalChain = null;
        }
    }

    public static boolean isActive() {
        return isActive;
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        cleanup();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (!isActive) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            prepareAndRenderEntities(event.getPoseStack(), event.getPartialTick(), event.getFrustum(), event.getCamera());
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            renderThermalParticles(event.getPoseStack(), event.getPartialTick(), event.getFrustum(), event.getCamera());
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            applyPostProcess(event.getPartialTick());
        }
    }

    private static boolean ensureChain(Minecraft mc) {
        if (thermalChain == null) {
            try {
                thermalChain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), THERMAL_EFFECT);
                thermalChain.resize(mc.getWindow().getWidth(), mc.getWindow().getHeight());
                lastWidth = mc.getWindow().getWidth();
                lastHeight = mc.getWindow().getHeight();
            } catch (Exception e) {
                e.printStackTrace();
                isActive = false;
                return false;
            }
        }

        if (lastWidth != mc.getWindow().getWidth() || lastHeight != mc.getWindow().getHeight()) {
            lastWidth = mc.getWindow().getWidth();
            lastHeight = mc.getWindow().getHeight();
            thermalChain.resize(lastWidth, lastHeight);
            seeThroughWalls = false;
        }
        return true;
    }

    private static void prepareAndRenderEntities(PoseStack poseStack, float partialTick, Frustum frustum, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!ensureChain(mc)) {
            return;
        }

        RenderTarget thermalBuffer = thermalChain.getTempTarget("thermal_buffer");
        thermalBuffer.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        thermalBuffer.clear(Minecraft.ON_OSX);

        // 复制主深度缓冲以实现方块遮挡，仅首次成功前尝试
        if (!seeThroughWalls) {
            if (mc.getMainRenderTarget().isStencilEnabled() && !thermalBuffer.isStencilEnabled()) {
                thermalBuffer.enableStencil();
            }
            try {
                thermalBuffer.copyDepthFrom(mc.getMainRenderTarget());
            } catch (Throwable ignored) {
                seeThroughWalls = true;
            }
        }

        thermalBuffer.bindWrite(true);
        poseStack.pushPose();
        {
            MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
            mc.getEntityRenderDispatcher().setRenderShadow(false);
            Vec3 cameraPos = camera.getPosition();
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity.distanceToSqr(cameraPos) > THERMAL_RANGE_SQ) {
                    continue;
                }
                if (mc.getEntityRenderDispatcher().shouldRender(entity, frustum, cameraPos.x(), cameraPos.y(), cameraPos.z())
                        || entity.hasIndirectPassenger(mc.player)) {
                    double lerpX = Mth.lerp(partialTick, entity.xo, entity.getX());
                    double lerpY = Mth.lerp(partialTick, entity.yo, entity.getY());
                    double lerpZ = Mth.lerp(partialTick, entity.zo, entity.getZ());

                    mc.getEntityRenderDispatcher().render(
                            entity,
                            lerpX - cameraPos.x,
                            lerpY - cameraPos.y,
                            lerpZ - cameraPos.z,
                            entity.getViewYRot(partialTick),
                            partialTick,
                            poseStack,
                            bufferSource,
                            15728880
                    );
                }
            }
            bufferSource.endBatch();
        }
        poseStack.popPose();
        mc.getMainRenderTarget().bindWrite(true);
    }

    private static boolean isThermalParticle(Particle particle) {
        return particle instanceof SmokeCloudParticle
                || particle instanceof RocketPropulsionSmokeParticle
                || particle instanceof ExplosionParticle
                || particle instanceof ExplosionSplashParticle
                || particle instanceof FireCloudParticle
                || particle instanceof MuzzleBlastParticle;
    }

    private static void renderThermalParticles(PoseStack poseStack, float partialTick, Frustum frustum, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        if (thermalChain == null || mc.level == null || mc.player == null) {
            return;
        }

        RenderTarget thermalBuffer = thermalChain.getTempTarget("thermal_buffer");
        var particles = ((ParticleEngineAccessor) mc.particleEngine).getParticles();
        if (particles.isEmpty()) {
            return;
        }

        RenderTarget previousTarget = Minecraft.useShaderTransparency()
                ? mc.levelRenderer.getParticlesTarget() : mc.getMainRenderTarget();
        PoseStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushPose();
        try {
            modelViewStack.mulPoseMatrix(poseStack.last().pose());
            RenderSystem.applyModelViewMatrix();
            mc.gameRenderer.lightTexture().turnOnLightLayer();
            RenderSystem.enableDepthTest();
            RenderSystem.setShader(GameRenderer::getParticleShader);
            thermalBuffer.bindWrite(true);

            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder builder = tesselator.getBuilder();
            ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT.begin(builder, mc.getTextureManager());
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.depthMask(false);
            Vec3 cameraPos = camera.getPosition();
            for (var type : THERMAL_PARTICLE_TYPES) {
                var queue = particles.get(type);
                if (queue == null) {
                    continue;
                }
                for (Particle particle : queue) {
                    if (!isThermalParticle(particle) || !particle.isAlive()) {
                        continue;
                    }
                    if (particle.getBoundingBox().getCenter().distanceToSqr(cameraPos) > THERMAL_RANGE_SQ) {
                        continue;
                    }
                    if (frustum != null && particle.shouldCull() && !frustum.isVisible(particle.getBoundingBox())) {
                        continue;
                    }
                    particle.render(builder, camera, partialTick);
                }
            }
            ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT.end(tesselator);
        } finally {
            modelViewStack.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            mc.gameRenderer.lightTexture().turnOffLightLayer();
            if (previousTarget != null) {
                previousTarget.bindWrite(true);
            } else {
                mc.getMainRenderTarget().bindWrite(true);
            }
        }
    }

    private static void applyPostProcess(float partialTick) {
        if (thermalChain == null) {
            return;
        }
        try {
            thermalChain.process(partialTick);
        } catch (Exception e) {
            e.printStackTrace();
            cleanup();
        }
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

}

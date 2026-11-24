package org.ywzj.vehicle.client.handler;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.util.context.ContextKey;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import org.ywzj.vehicle.client.render.RenderScene;
import org.ywzj.vehicle.client.render.entity.ModelEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.client.render.DistantVehicleState;
import org.ywzj.vehicle.client.render.DistantVehicleState.Snapshot;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.message.ServerBroadcastEntities;

import java.util.*;

@EventBusSubscriber(value = Dist.CLIENT)
public final class DistantVehicleRenderHandler {

    private static final Map<Integer, DistantVehicleState> VEHICLES = new HashMap<>();
    private static final Set<UUID> RENDERED = new HashSet<>();
    private static final ContextKey<List<DistantGeometry>> GEOMETRY = new ContextKey<>(YwzjVehicle.modLocation("distant_vehicles"));
    private record DistantGeometry(RenderScene scene, Vec3 offset, float scale) {}
    private static ClientLevel level;
    private static int clientTicks;
    private static int interval = 5;
    private static long lastServerTick = Long.MIN_VALUE;
    private static double clockRate = 1;
    private static double lastReceiveTime;

    public static void receive(ServerBroadcastEntities message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().identifier().equals(message.dimension)) {
            return;
        }
        ensureLevel(mc.level);
        if (message.tick <= lastServerTick) {
            return;
        }
        double now = clientTicks + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double oldTime = renderTime(now);
        if (lastServerTick != Long.MIN_VALUE && now > lastReceiveTime) {
            double rate = Mth.clamp((message.tick - lastServerTick) / (now - lastReceiveTime), 0.05, 1.25);
            clockRate += (rate - clockRate) * 0.25;
        }
        interval = message.interval;
        lastServerTick = message.tick;
        lastReceiveTime = now;
        Set<Integer> present = new HashSet<>();
        if (AllConfigs.server.extendedRenderDistance.get() > 0) {
            for (ServerBroadcastEntities.BroadcastEntity entity : message.entities) {
                if (entity.renderData() == null) {
                    continue;
                }
                Snapshot snapshot = Snapshot.of(entity);
                present.add(snapshot.id());
                DistantVehicleState state = VEHICLES.get(snapshot.id());
                if (state == null || !state.latest().uuid().equals(snapshot.uuid())
                        || !state.latest().type().equals(snapshot.type())
                        || !state.latest().vehicleId().equals(snapshot.vehicleId())) {
                    state = new DistantVehicleState();
                    VEHICLES.put(snapshot.id(), state);
                }
                state.accept(message.tick, snapshot, oldTime, renderTime(now), now, interval);
            }
        }
        VEHICLES.keySet().retainAll(present);
    }

    private static double renderTime(double now) {
        // 留出一个同步周期及少量抖动余量，按服务端时间在已知快照间播放。
        return lastServerTick + (now - lastReceiveTime) * clockRate - interval - Math.min(2, interval * 0.25);
    }

    private static void ensureLevel(ClientLevel current) {
        if (level != current) {
            VEHICLES.clear();
            RENDERED.clear();
            lastServerTick = Long.MIN_VALUE;
            clientTicks = 0;
            clockRate = 1;
            level = current;
        }
    }

    public static void onVehicleRendered(AbstractVehicle vehicle, float partialTick) {
        if (vehicle.remote || level != vehicle.level()) {
            return;
        }
        RENDERED.add(vehicle.getUUID());
        DistantVehicleState state = VEHICLES.get(vehicle.getId());
        if (state != null && state.latest().uuid().equals(vehicle.getUUID())) {
            state.rememberTracked(vehicle, partialTick, clientTicks + partialTick);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ensureLevel(mc.level);
        if (level != null && !mc.isPaused()) {
            clientTicks++;
            if (clientTicks - lastReceiveTime > Math.max(100, interval * 5L)) {
                VEHICLES.clear();
                lastServerTick = Long.MIN_VALUE;
                clockRate = 1;
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() == level) {
            ensureLevel(null);
        }
    }

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ensureLevel(event.getLevel());
        RENDERED.clear();
        event.getRenderState().setRenderData(GEOMETRY, List.of());
        float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        // Only states selected by the world extractor count; previews and thermal extraction do not.
        for (var rendered : event.getRenderState().entityRenderStates) {
            if (rendered instanceof ModelEntityRenderer.State model
                    && model.entityId != 0
                    && level.getEntity(model.entityId) instanceof AbstractVehicle vehicle
                    && vehicle.getUUID().equals(model.entityUuid)) {
                onVehicleRendered(vehicle, partialTick);
            }
        }
        double distance = AllConfigs.server.extendedRenderDistance.get();
        if (mc.player == null || distance <= 0 || VEHICLES.isEmpty()
                || event.getCamera().getFluidInCamera() != FogType.NONE
                || mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS)) {
            return;
        }
        // 26.3 uses a reversed-depth projection, so read the camera's explicit far plane.
        double far = event.getRenderState().cameraRenderState.depthFar;
        if (!Double.isFinite(far) || far <= 0) return;
        double now = clientTicks + partialTick;
        Vec3 camera = event.getCamera().position();
        List<DistantGeometry> geometry = new ArrayList<>();
        for (DistantVehicleState state : VEHICLES.values()) {
            UUID uuid = state.latest().uuid();
            if (RENDERED.contains(uuid) || mc.player.getRootVehicle().getUUID().equals(uuid)
                    || (mc.getCameraEntity() != null && mc.getCameraEntity().getRootVehicle().getUUID().equals(uuid))) {
                continue;
            }
            var tracked = level.getEntity(state.latest().id());
            if (tracked instanceof AbstractVehicle vehicle && vehicle.getUUID().equals(uuid) && vehicle.isInvisible()) {
                continue;
            }
            DistantVehicleState.Pose pose = state.renderPose(renderTime(now), now, interval);
            Vec3 offset = pose.position().subtract(camera);
            if (offset.lengthSqr() > distance * distance) continue;
            float radius = state.latest().radius();
            float scale = (float) Math.min(1, far * 0.8 / (offset.length() + radius));
            Vec3 renderOffset = offset.scale(scale);
            AABB bounds = AABB.ofSize(camera.add(renderOffset), radius * scale * 2,
                    radius * scale * 2, radius * scale * 2);
            if (!event.getFrustum().isVisible(bounds)) continue;
            AbstractVehicle vehicle = state.vehicle(level);
            if (vehicle == null) continue;
            state.applyPose(vehicle, pose, clientTicks);
            int light = level.hasChunkAt(vehicle.blockPosition())
                    ? LightCoordsUtil.getLightCoords(level, vehicle.blockPosition()) : LightCoordsUtil.pack(0, 15);
            var renderer = mc.getEntityRenderDispatcher().getRenderer(vehicle);
            if (renderer instanceof ModelEntityRenderer<?> model) {
                @SuppressWarnings("unchecked")
                ModelEntityRenderer<AbstractVehicle> vehicleRenderer = (ModelEntityRenderer<AbstractVehicle>) model;
                RenderScene scene = RenderScene.extract(buffers -> vehicleRenderer.render(vehicle, vehicle.getYRot(),
                        partialTick, new PoseStack(), buffers, light));
                geometry.add(new DistantGeometry(scene, renderOffset, scale));
            }
        }
        event.getRenderState().setRenderData(GEOMETRY, List.copyOf(geometry));
    }

    // Draw before the vehicle post-process effects, using the world's existing depth attachment.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void render(RenderLevelStageEvent.AfterLevel event) {
        List<DistantGeometry> geometry = event.getLevelRenderState().getRenderData(GEOMETRY);
        if (geometry == null || geometry.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        var target = mc.gameRenderer.mainRenderTarget();
        var storage = new SubmitNodeStorage();
        var pose = new PoseStack();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.mul(event.getModelViewMatrix());
            for (DistantGeometry entry : geometry) {
                pose.pushPose();
                try {
                    pose.translate(entry.offset.x, entry.offset.y, entry.offset.z);
                    pose.scale(entry.scale, entry.scale, entry.scale);
                    entry.scene.submit(pose, storage);
                } finally {
                    pose.popPose();
                }
            }
            try (var frame = mc.gameRenderer.featureRenderDispatcher().prepareFrame(storage);
                 var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                         () -> "Distant vehicles", target.getColorTextureView(), Optional.empty(),
                         target.getDepthTextureView(), OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("Fog", mc.gameRenderer.fogRenderer.getBuffer(FogRenderer.FogMode.NONE));
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        } finally {
            modelView.popMatrix();
        }
    }

}

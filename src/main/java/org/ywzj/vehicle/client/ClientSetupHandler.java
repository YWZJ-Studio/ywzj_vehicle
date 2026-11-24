package org.ywzj.vehicle.client;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.GeoItemRenderers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllBlockEntities;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.all.AllParticleTypes;
import org.ywzj.vehicle.client.gui.*;
import org.ywzj.vehicle.client.particle.*;
import org.ywzj.vehicle.client.render.entity.block.FigureBoxBlockRenderer;
import org.ywzj.vehicle.client.render.entity.block.MachineMaxBlockRenderer;
import org.ywzj.vehicle.client.render.entity.misc.FakePlayerRenderer;
import org.ywzj.vehicle.client.render.entity.misc.ParagliderCanopyRenderer;
import org.ywzj.vehicle.client.render.entity.misc.RadarMarkerRenderer;
import org.ywzj.vehicle.client.render.entity.vehicle.DumpTruckRenderer;
import org.ywzj.vehicle.client.render.entity.vehicle.VehiclePartRender;
import org.ywzj.vehicle.client.render.entity.vehicle.VehicleRender;
import org.ywzj.vehicle.client.render.entity.vehicle.Ztl11Renderer;
import org.ywzj.vehicle.client.render.entity.weapon.AmmoEntityRenderer;
import org.ywzj.vehicle.client.render.entity.weapon.BulletEntityRenderer;
import org.ywzj.vehicle.client.render.entity.weapon.DecoyFlareEntityRenderer;
import org.ywzj.vehicle.client.render.entity.weapon.RocketPropelledEntityRenderer;
import org.ywzj.vehicle.client.render.item.*;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.client.shader.ThermalHandler;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.entity.weapon.GrenadeEntity;
import org.ywzj.vehicle.particle.TrackParticle;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(value = Dist.CLIENT)
public class ClientSetupHandler {

    @SuppressWarnings("removal")
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var minecraft = Minecraft.getInstance();
            var dispatcher = minecraft.getBlockEntityRenderDispatcher();
            var models = minecraft.getEntityModels();
            GeoItemRenderers.register(AllItems.VEHICLE_SPAWN_ITEM.get(), new VehicleSpawnItemRenderer(dispatcher, models));
            GeoItemRenderers.register(AllItems.PLAIN_TEXTURE_ITEM.get(), new PlainTextureItemRenderer(dispatcher, models));
            GeoItemRenderers.register(AllItems.MACHINE_MAX_BLOCK.get(), new MachineMaxBlockItemRenderer(dispatcher, models));
            GeoItemRenderers.register(AllItems.FIGURE_BOX.get(), new FigureBoxItemRenderer(dispatcher, models));
            GeoItemRenderers.register(AllItems.DECORATION_ITEM.get(), new DecorationItemRenderer(dispatcher, models));
            GeoItemRenderers.register(AllItems.REPAIR_TOOL.get(), new RepairItemRenderer());
        });
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.NONE_VEHICLE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.VEHICLE_PART.get(), VehiclePartRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.WHEELED_VEHICLE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.TRACKED_VEHICLE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.VESSEL_VEHICLE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.ROTARY_WING_VEHICLE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.FIXED_WING_VEHICLE.get(), VehicleRender::new));

        event.enqueueWork(() -> EntityRenderers.register(AllEntities.LAV150.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.ZTL11.get(), Ztl11Renderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.ZTZ99A.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.Z10.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.MOTORCYCLE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.DUMP_TRUCK.get(), DumpTruckRenderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.HIACE.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.QUADCOPTER.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.M1A2.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.CSSA5.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.AH64D.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.LAV_AD.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.BGM_71_TOW.get(), VehicleRender::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.HTF5980.get(), VehicleRender::new));

        event.enqueueWork(() -> EntityRenderers.register(AllEntities.BULLET.get(), BulletEntityRenderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.ROCKET.get(),
                ctx -> new RocketPropelledEntityRenderer<>(ctx, AmmoEntity::getWeaponId, InternalAssets.ROCKET_57MM_MODEL, InternalAssets.ROCKET_57MM_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.AERIAL_BOMB.get(),
                ctx -> new AmmoEntityRenderer<>(ctx, AmmoEntity::getWeaponId, InternalAssets.AERIAL_BOMB_MODEL, InternalAssets.AERIAL_BOMB_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.MISSILE.get(),
                ctx -> new RocketPropelledEntityRenderer<>(ctx, AmmoEntity::getWeaponId, InternalAssets.MISSILE_AKD10_MODEL, InternalAssets.MISSILE_AKD10_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.SMOKE_GRENADE.get(),
                ctx -> new AmmoEntityRenderer<>(ctx, GrenadeEntity::getWeaponId, InternalAssets.GRENADE_40MM_MODEL, InternalAssets.GRENADE_40MM_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.APS_GRENADE.get(),
                ctx -> new AmmoEntityRenderer<>(ctx, GrenadeEntity::getWeaponId, InternalAssets.GRENADE_40MM_MODEL, InternalAssets.GRENADE_40MM_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.FRAG_GRENADE.get(),
                ctx -> new AmmoEntityRenderer<>(ctx, GrenadeEntity::getWeaponId, InternalAssets.GRENADE_40MM_MODEL, InternalAssets.GRENADE_40MM_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.DECOY_FLARE.get(), DecoyFlareEntityRenderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.WATER.get(), NoopRenderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.FIRE.get(), NoopRenderer::new));

        event.enqueueWork(() -> EntityRenderers.register(AllEntities.FAKE_PLAYER.get(), FakePlayerRenderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.RADAR_MARKER.get(), RadarMarkerRenderer::new));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.PARAGLIDER_CANOPY.get(), ParagliderCanopyRenderer::new));
        BlockEntityRenderers.register(AllBlockEntities.FIGURE_BOX_BLOCK_ENTITY.get(), FigureBoxBlockRenderer::new);
        BlockEntityRenderers.register(AllBlockEntities.MACHINE_MAX_BLOCK_ENTITY.get(), MachineMaxBlockRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterHud(RegisterGuiLayersEvent event) {
        event.registerBelowAll(YwzjVehicle.modLocation("vehicle_scope"), new VehicleScopeOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle"), new VehicleOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_status"), new VehicleStatusOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_rotary_wing"), new RotaryWingVehicleOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_fixed_wing"), new FixedWingVehicleOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_aim_at"), new VehicleAimAtOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_weapon"), new VehicleWeaponOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_hit_indicator"), new VehicleHitIndicatorOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_radar"), new VehicleRadarOverlay());
        event.registerBelow(VanillaGuiLayers.CHAT, YwzjVehicle.modLocation("vehicle_debug"), new VehicleDebugOverlay());
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(AllParticleTypes.DUST_SMOKE.get(), DustSmokeParticle::provider);
        event.registerSpriteSet(AllParticleTypes.DUST_STONE.get(), DustStoneParticle::provider);
        event.registerSpriteSet(AllParticleTypes.TRACK.get(), TrackParticle.Factory::new);
        event.registerSpriteSet(AllParticleTypes.TRACK_DUST.get(), TrackDustParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.CHANGING_CLOUD.get(), SmokeCloudParticle::provider);
        event.registerSpriteSet(AllParticleTypes.FIXED_CLOUD.get(), SmokeCloudParticle::provider);
        event.registerSpriteSet(AllParticleTypes.MISSILE_TRAIL.get(), MissileTrailParticle.Provider::new);
        event.registerSpecial(AllParticleTypes.BULLET_HOLE.get(), new BulletHoleParticle.Provider());
    }

    @SubscribeEvent
    public static void onRegisterResourceListener(AddClientReloadListenersEvent event) {
        List<Identifier> ids = new ArrayList<>();
        ClientAssetsManager.INSTANCE.registerListeners(listener -> {
            var id = YwzjVehicle.modLocation("client_assets_" + ids.size());
            event.addListener(id, listener);
            if (!ids.isEmpty()) event.addDependency(ids.getLast(), id);
            ids.add(id);
        });
        event.addListener(YwzjVehicle.modLocation("post_effects"), new ThermalHandler());
    }

}

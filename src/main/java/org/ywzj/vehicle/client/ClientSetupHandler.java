package org.ywzj.vehicle.client;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.*;
import org.ywzj.vehicle.client.gui.*;
import org.ywzj.vehicle.client.particle.*;
import org.ywzj.vehicle.client.render.entity.block.FigureBoxBlockRenderer;
import org.ywzj.vehicle.client.render.entity.block.GasStationBlockRenderer;
import org.ywzj.vehicle.client.render.entity.block.MachineMaxBlockRenderer;
import org.ywzj.vehicle.client.render.entity.misc.FakePlayerRenderer;
import org.ywzj.vehicle.client.render.entity.misc.ParagliderCanopyRenderer;
import org.ywzj.vehicle.client.render.entity.vehicle.VehiclePartRender;
import org.ywzj.vehicle.client.render.entity.vehicle.VehicleRender;
import org.ywzj.vehicle.client.render.entity.vehicle.custom.DumpTruckRenderer;
import org.ywzj.vehicle.client.render.entity.vehicle.custom.Ztl11Renderer;
import org.ywzj.vehicle.client.render.entity.weapon.AmmoEntityRenderer;
import org.ywzj.vehicle.client.render.entity.weapon.BulletEntityRenderer;
import org.ywzj.vehicle.client.render.entity.weapon.DecoyFlareEntityRenderer;
import org.ywzj.vehicle.client.render.entity.weapon.RocketPropelledEntityRenderer;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.client.screen.GasStationScreen;
import org.ywzj.vehicle.client.screen.VehicleContainerScreen;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.entity.weapon.GrenadeEntity;
import org.ywzj.vehicle.particle.TrackParticle;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT, modid = YwzjVehicle.MOD_ID)
public class ClientSetupHandler {

    @SuppressWarnings("removal")
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(AllMenus.VEHICLE_CONTAINER.get(), VehicleContainerScreen::new));
        event.enqueueWork(() -> MenuScreens.register(AllMenus.GAS_STATION.get(), GasStationScreen::new));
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
                ctx -> new RocketPropelledEntityRenderer<>(ctx, InternalAssets.ROCKET_57MM_MODEL, InternalAssets.ROCKET_57MM_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.AERIAL_BOMB.get(),
                ctx -> new AmmoEntityRenderer<>(ctx, AmmoEntity::getWeaponId, InternalAssets.AERIAL_BOMB_MODEL, InternalAssets.AERIAL_BOMB_TEXTURE)));
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.MISSILE.get(),
                ctx -> new RocketPropelledEntityRenderer<>(ctx, InternalAssets.MISSILE_AKD10_MODEL, InternalAssets.MISSILE_AKD10_TEXTURE)));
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
        event.enqueueWork(() -> EntityRenderers.register(AllEntities.PARAGLIDER_CANOPY.get(), ParagliderCanopyRenderer::new));

        ItemBlockRenderTypes.setRenderLayer(AllBlocks.FIGURE_BOX_BLOCK.get(), RenderType.cutout());
        BlockEntityRenderers.register(AllBlockEntities.FIGURE_BOX_BLOCK_ENTITY.get(), FigureBoxBlockRenderer::new);
        ItemBlockRenderTypes.setRenderLayer(AllBlocks.MACHINE_MAX_BLOCK.get(), RenderType.cutout());
        BlockEntityRenderers.register(AllBlockEntities.MACHINE_MAX_BLOCK_ENTITY.get(), MachineMaxBlockRenderer::new);
        BlockEntityRenderers.register(AllBlockEntities.GAS_STATION_BLOCK_ENTITY.get(), GasStationBlockRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterHud(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll("vehicle_scope", new VehicleScopeOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle", new VehicleOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_status", new VehicleStatusOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_rotary_wing", new RotaryWingVehicleOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_fixed_wing", new FixedWingVehicleOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_aim_at", new VehicleAimAtOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_weapon", new VehicleWeaponOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_hit_indicator", new VehicleHitIndicatorOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_radar", new VehicleRadarOverlay());
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), "vehicle_debug", new VehicleDebugOverlay());
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(AllParticleTypes.DUST_SMOKE.get(), DustSmokeParticle::provider);
        event.registerSpriteSet(AllParticleTypes.DUST_STONE.get(), DustStoneParticle::provider);
        event.registerSpriteSet(AllParticleTypes.EXPLOSION_BURST.get(), ExplosionParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.EXPLOSION_SPLASH.get(), ExplosionSplashParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.EXPLOSION_SMOKE.get(), ExplosionParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.FIRE_CLOUD.get(), FireCloudParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.MUZZLE_BLAST.get(), MuzzleBlastParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.TRACK.get(), TrackParticle.Factory::new);
        event.registerSpriteSet(AllParticleTypes.TRACK_DUST.get(), TrackDustParticle.Provider::new);
        event.registerSpriteSet(AllParticleTypes.CHANGING_CLOUD.get(), SmokeCloudParticle::provider);
        event.registerSpriteSet(AllParticleTypes.FIXED_CLOUD.get(), SmokeCloudParticle::provider);
        event.registerSpriteSet(AllParticleTypes.ROCKET_PROPULSION_SMOKE.get(), RocketPropulsionSmokeParticle.Provider::new);
        event.registerSpecial(AllParticleTypes.BULLET_HOLE.get(), new BulletHoleParticle.Provider());
    }

    @SubscribeEvent
    public static void onRegisterResourceListener(RegisterClientReloadListenersEvent event) {
        ClientAssetsManager.INSTANCE.registerListeners(event::registerReloadListener);
    }

}

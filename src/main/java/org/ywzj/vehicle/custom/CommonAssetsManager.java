package org.ywzj.vehicle.custom;

import com.google.gson.JsonElement;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.api.custom.IStructureModelManager;
import org.ywzj.vehicle.api.custom.IVehicleDataManager;
import org.ywzj.vehicle.api.custom.IVehicleWeaponManager;
import org.ywzj.vehicle.network.Channel;
import org.ywzj.vehicle.network.SliceReassembler;
import org.ywzj.vehicle.network.message.ServerSlicedPacket;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CommonAssetsManager {

    public static volatile CommonAssetsManager INSTANCE;
    private final StructureModelManager structureModelManager = new StructureModelManager();
    private final VehicleWeaponManager vehicleWeaponManager = new VehicleWeaponManager();
    private final VehicleDataManager vehicleDataManager = new VehicleDataManager();
    private final ScriptManager scriptManager = new ScriptManager();
    private byte[][] compressedSlices;

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        var next = new CommonAssetsManager();
        event.addListener(next.structureModelManager);
        event.addListener(next.vehicleWeaponManager);
        event.addListener(next.scriptManager);
        event.addListener((barrier, resources, preparationProfiler, reloadProfiler, backgroundExecutor, gameExecutor) ->
                CompletableFuture.supplyAsync(() -> next.vehicleDataManager.prepare(resources, preparationProfiler), backgroundExecutor)
                        .thenCompose(barrier::wait)
                        .thenAcceptAsync(vehicles -> next.finishReload(vehicles, resources, reloadProfiler), gameExecutor));
    }

    public void reload(ResourceManager resources) {
        var next = new CommonAssetsManager();
        var profiler = InactiveProfiler.INSTANCE;
        next.structureModelManager.apply(next.structureModelManager.prepare(resources, profiler), resources, profiler);
        next.vehicleWeaponManager.apply(next.vehicleWeaponManager.prepare(resources, profiler), resources, profiler);
        next.scriptManager.apply(next.scriptManager.prepare(resources, profiler), resources, profiler);
        next.finishReload(next.vehicleDataManager.prepare(resources, profiler), resources, profiler);
        next.sendTo(PacketDistributor.ALL.noArg());
    }

    private void finishReload(Map<ResourceLocation, JsonElement> vehicles, ResourceManager resources, ProfilerFiller profiler) {
        var payload = new CommonAssetsPayload(structureModelManager.getModelCache(), structureModelManager.getAnimationCache(),
                vehicleWeaponManager.getCache(), vehicleDataManager.getCache());
        compressedSlices = SliceReassembler.sliceData(payload.compress());
        var previous = INSTANCE;
        INSTANCE = this;
        try {
            vehicleDataManager.apply(vehicles, resources, profiler);
        } catch (RuntimeException | Error e) {
            INSTANCE = previous;
            throw e;
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        INSTANCE = null;
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        var assets = INSTANCE;
        if (assets != null) {
            assets.sendTo(event.getPlayer() == null ? PacketDistributor.ALL.noArg() : PacketDistributor.PLAYER.with(event::getPlayer));
        }
    }

    private void sendTo(PacketDistributor.PacketTarget target) {
        UUID id = UUID.randomUUID();
        for (int i = 0; i < compressedSlices.length; i++) {
            Channel.CHANNEL.send(target, new ServerSlicedPacket(id, i, compressedSlices.length, compressedSlices[i]));
        }
    }

    public static void fromNetwork(FriendlyByteBuf buf) {
        try {
            var payload = CommonAssetsPayload.decompress(buf);
            StructureModelManager.fromNetwork(payload.models(), payload.animations());
            VehicleWeaponManager.fromNetwork(payload.weapons());
            VehicleDataManager.fromNetwork(payload.vehicles());
        } catch (Exception exception) {
            YwzjVehicle.LOGGER.error("Failed to read common assets from network", exception);
        }
    }

    public static IStructureModelManager structureModelManager() {
        var assets = INSTANCE;
        return assets != null ? assets.structureModelManager : StructureModelManager.ClientCache.INSTANCE;
    }

    public static IVehicleWeaponManager vehicleWeaponManager() {
        var assets = INSTANCE;
        return assets != null ? assets.vehicleWeaponManager : VehicleWeaponManager.ClientCache.INSTANCE;
    }

    public static IVehicleDataManager vehicleDataManager() {
        var assets = INSTANCE;
        return assets != null ? assets.vehicleDataManager : VehicleDataManager.ClientCache.INSTANCE;
    }

    public ScriptManager vehicleScriptManager() {
        return scriptManager;
    }

}

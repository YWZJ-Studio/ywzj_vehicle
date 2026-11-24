package org.ywzj.vehicle.command.sub;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.fml.loading.FMLLoader;
import org.apache.commons.lang3.time.StopWatch;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.custom.CommonAssetsManager;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.NbtUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class ReloadCommand {

    private static final String RELOAD_NAME = "reload";

    public static LiteralArgumentBuilder<CommandSourceStack> get() {
        LiteralArgumentBuilder<CommandSourceStack> reloadCommand = Commands.literal(RELOAD_NAME);
        reloadCommand.executes(ReloadCommand::reload);
        return reloadCommand;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        StopWatch watch = StopWatch.createStarted();
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();
        CommonAssetsManager.INSTANCE.reload(server.getResourceManager());
        AllConfigs.loadExternal();
        CompletableFuture<Void> clientReload = CompletableFuture.completedFuture(null);
        if (FMLLoader.getCurrent().getDist().isClient()) {
            Minecraft client = Minecraft.getInstance();
            clientReload = client.submit(() -> {
                ClientAssetsManager.INSTANCE.reload(client.getResourceManager());
                LocalPlayer player = client.player;
                if (player != null) {
                    CreativeModeTabs.tryRebuildTabContents(player.connection.enabledFeatures(), true, player.level().registryAccess());
                }
            });
        }
        clientReload.whenCompleteAsync((ignored, error) -> {
            if (error != null) {
                YwzjVehicle.LOGGER.error("Failed to reload client vehicle assets", error);
                source.sendFailure(Component.translatable("commands.reload.failure"));
                return;
            }
            reloadAllVehicles(source);
            watch.stop();
            double time = watch.getTime(TimeUnit.MICROSECONDS) / 1000.0;
            source.sendSystemMessage(Component.translatable("commands.vehicle.reload.success", time));
        }, server);
        return Command.SINGLE_SUCCESS;
    }

    private static void reloadAllVehicles(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        record VehicleSnapshot(
                Identifier type,
                CompoundTag nbt,
                ServerLevel level
        ) {}
        List<VehicleSnapshot> snapshots = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof AbstractVehicle vehicle)) {
                    continue;
                }
                CompoundTag nbt = new CompoundTag();
                NbtUtil.saveEntity(vehicle, nbt);
                snapshots.add(new VehicleSnapshot(
                        EntityType.getKey(vehicle.getType()),
                        nbt,
                        level
                ));
                vehicle.discard();
            }
        }
        for (VehicleSnapshot snapshot : snapshots) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(snapshot.type());
            if (type == null) {
                continue;
            }
            Entity entity = type.create(snapshot.level(), EntitySpawnReason.LOAD);
            if (entity == null) {
                continue;
            }
            NbtUtil.loadEntity(entity, snapshot.nbt());
            snapshot.level().addFreshEntity(entity);
        }
    }

}

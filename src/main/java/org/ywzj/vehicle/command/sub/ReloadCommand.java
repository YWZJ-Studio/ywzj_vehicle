package org.ywzj.vehicle.command.sub;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.commons.lang3.time.StopWatch;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.custom.CommonAssetsManager;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class ReloadCommand {

    private static final String RELOAD_NAME = "reload";

    private record VehicleSnapshot(
            ResourceLocation type,
            CompoundTag nbt,
            ServerLevel level
    ) {}

    public static LiteralArgumentBuilder<CommandSourceStack> get() {
        LiteralArgumentBuilder<CommandSourceStack> reloadCommand = Commands.literal(RELOAD_NAME);
        reloadCommand.executes(ReloadCommand::reload);
        return reloadCommand;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        StopWatch watch = StopWatch.createStarted();
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();
        try {
            CommonAssetsManager.INSTANCE.reload(server.getResourceManager());
        } catch (RuntimeException e) {
            YwzjVehicle.LOGGER.error("Failed to reload common vehicle assets", e);
            source.sendFailure(Component.translatable("commands.reload.failure"));
            return 0;
        }
        AllConfigs.loadExternal();
        CompletableFuture<Void> clientReload = DistExecutor.unsafeCallWhenOn(Dist.CLIENT, () -> () -> {
            Minecraft client = Minecraft.getInstance();
            return client.submit(() -> ClientAssetsManager.INSTANCE.reload(client.getResourceManager()))
                    .thenCompose(reload -> reload)
                    .thenRunAsync(() -> {
                        LocalPlayer player = client.player;
                        if (player != null) {
                            CreativeModeTabs.tryRebuildTabContents(player.connection.enabledFeatures(), true, player.level().registryAccess());
                        }
                    }, client);
        });
        if (clientReload == null) {
            clientReload = CompletableFuture.completedFuture(null);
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
        List<VehicleSnapshot> snapshots = new ArrayList<>();
        List<AbstractVehicle> vehicles = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof AbstractVehicle vehicle)) {
                    continue;
                }
                CompoundTag nbt = new CompoundTag();
                vehicle.saveWithoutId(nbt);
                snapshots.add(new VehicleSnapshot(
                        EntityType.getKey(vehicle.getType()),
                        nbt,
                        level
                ));
                vehicles.add(vehicle);
            }
        }
        vehicles.forEach(AbstractVehicle::discard);
        for (VehicleSnapshot snapshot : snapshots) {
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(snapshot.type());
            if (type == null) {
                continue;
            }
            Entity entity = type.create(snapshot.level());
            if (entity == null) {
                continue;
            }
            entity.load(snapshot.nbt());
            snapshot.level().addFreshEntity(entity);
        }
    }

}

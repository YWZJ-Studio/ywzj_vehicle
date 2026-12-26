package org.ywzj.vehicle.network.message;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;

import java.util.function.Supplier;

public record ServerVehicleSupport(int entityId, int vehicleId, Vec3 position, float yaw, float headYaw, float pitch) {

    public static void encode(ServerVehicleSupport message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.entityId);
        buffer.writeVarInt(message.vehicleId);
        if (message.vehicleId != -1) {
            buffer.writeVector3f(message.position.toVector3f());
            buffer.writeFloat(message.yaw);
            buffer.writeFloat(message.headYaw);
            buffer.writeFloat(message.pitch);
        }
    }

    public static ServerVehicleSupport decode(FriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt();
        int vehicleId = buffer.readVarInt();
        return vehicleId == -1 ? new ServerVehicleSupport(entityId, -1, Vec3.ZERO, 0, 0, 0)
                : new ServerVehicleSupport(entityId, vehicleId, new Vec3(buffer.readVector3f()),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }

    public static void handle(ServerVehicleSupport message, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.setPacketHandled(true);
        context.enqueueWork(() -> {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                var entity = level.getEntity(message.entityId);
                if (entity instanceof LivingEntity living) {
                    VehicleSupport.receive(living, message);
                } else if (entity instanceof ItemEntity item) {
                    VehicleSupport.receive(item, message);
                } else if (entity instanceof AbstractVehicle carried) {
                    VehicleSupport.receive(carried, message);
                }
            }
        });
    }

}

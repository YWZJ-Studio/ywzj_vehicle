package org.ywzj.vehicle.network.message;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;

import java.util.function.Supplier;

public record ClientVehicleSupport(int vehicleId, Vec3 position, float yaw, float pitch, boolean onGround) {

    public static void encode(ClientVehicleSupport message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.vehicleId);
        buffer.writeVector3f(message.position.toVector3f());
        buffer.writeFloat(message.yaw);
        buffer.writeFloat(message.pitch);
        buffer.writeBoolean(message.onGround);
    }

    public static ClientVehicleSupport decode(FriendlyByteBuf buffer) {
        return new ClientVehicleSupport(buffer.readVarInt(), new Vec3(buffer.readVector3f()),
                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean());
    }

    public static void handle(ClientVehicleSupport message, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.setPacketHandled(true);
        context.enqueueWork(() -> {
            var player = context.getSender();
            if (player != null) {
                VehicleSupport.movePlayer(player, message);
            }
        });
    }

}

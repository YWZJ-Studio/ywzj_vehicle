package org.ywzj.vehicle.vehicle.control;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.message.ClientVehicleMoveControl;
import org.ywzj.vehicle.vehicle.part.PartUnit;

import java.util.function.Supplier;

public class ControlUnit {

    private final PartUnit<?> partUnit;
    public boolean holdGear;
    public boolean forward;
    public boolean backward;
    public boolean left;
    public boolean right;
    public boolean up;
    public boolean down;
    public boolean leftYaw;
    public boolean rightYaw;
    public boolean functionalUp;
    public boolean functionalDown;
    public boolean functionalLeft;
    public boolean functionalRight;
    public float xRot;
    public boolean xRotKeep;
    public float yRot;
    public boolean yRotKeep;

    public ControlUnit(PartUnit<?> partUnit) {
        this.partUnit = partUnit;
    }

    public LivingEntity getOperator() {
        return partUnit == null ? null : partUnit.getPassenger();
    }

    public void reset() {
        holdGear = false;
        forward = false;
        backward = false;
        left = false;
        right = false;
        up = false;
        down = false;
        leftYaw = false;
        rightYaw = false;
        functionalUp = false;
        functionalDown = false;
        functionalLeft = false;
        functionalRight = false;
        xRot = 0;
        xRotKeep = false;
        yRot = 0;
        yRotKeep = false;
    }

    public void update(ClientVehicleMoveControl message) {
        if (message.forward || message.backward) {
            holdGear = false;
        }
        forward = message.forward;
        backward = message.backward;
        left = message.left;
        right = message.right;
        up = message.up;
        down = message.down;
        leftYaw = message.leftYaw;
        rightYaw = message.rightYaw;
        functionalUp = message.functionalUp;
        functionalDown = message.functionalDown;
        functionalLeft = message.functionalLeft;
        functionalRight = message.functionalRight;
        xRot = message.xRot;
        xRotKeep = message.xRotKeep;
        yRot = message.yRot;
        yRotKeep = message.yRotKeep;
    }

    public static void onClientMessageReceived(ClientVehicleMoveControl message, Supplier<NetworkEvent.Context> ctxSupplier) {
        var player = ctxSupplier.get().getSender();
        if (player == null || !(player.getVehicle() instanceof AbstractVehicle vehicle) || vehicle.getId() != message.vehicleEntityId) {
            return;
        }
        PartUnit<?> partUnit = vehicle.getOwnOperatorUnit(player);
        if (partUnit != null && partUnit.getPassenger() == player) {
            partUnit.controlUnit.update(message);
        }
    }

}

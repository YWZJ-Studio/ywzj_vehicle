package org.ywzj.vehicle.network.message;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.part.LightUnit;
import org.ywzj.vehicle.vehicle.part.SwitchableUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class ClientVehicleAction {

    public int vehicleEntityId;
    public boolean openInventory;
    public boolean leaveVehicle;
    public int gearShift;
    public boolean toggleEngine;
    public Boolean hornOn;
    public String lightGroup;
    public boolean toggleLandingGear;
    public boolean toggleAirbrake;
    public boolean toggleControlAssist;
    public boolean toggleAerobaticSmoke;
    public int aerobaticSmokeR;
    public int aerobaticSmokeG;
    public int aerobaticSmokeB;
    public boolean togglePartUnitState;
    public int partUnitIndex;
    public boolean lockEntity;
    public int lockedEntityId;
    public boolean shoot;
    public int weaponIndex;
    public List<AimContext> aimContexts = new ArrayList<>();
    public float xAimRot;
    public float yAimRot;

    public ClientVehicleAction() {}

    public static ClientVehicleAction decode(FriendlyByteBuf buf) {
        ClientVehicleAction control = new ClientVehicleAction();
        control.vehicleEntityId = buf.readInt();
        control.openInventory = buf.readBoolean();
        if (control.openInventory) {
            return control;
        }
        control.leaveVehicle = buf.readBoolean();
        if (control.leaveVehicle) {
            return control;
        }
        control.gearShift = buf.readByte();
        if (control.gearShift != 0) {
            return control;
        }
        control.toggleEngine = buf.readBoolean();
        if (control.toggleEngine) {
            return control;
        }
        if (buf.readBoolean()) {
            control.hornOn = buf.readBoolean();
            return control;
        }
        if (buf.readBoolean()) {
            control.lightGroup = buf.readUtf();
            return control;
        }
        control.toggleLandingGear = buf.readBoolean();
        if (control.toggleLandingGear) {
            return control;
        }
        control.toggleAirbrake = buf.readBoolean();
        if (control.toggleAirbrake) {
            return control;
        }
        control.toggleControlAssist = buf.readBoolean();
        if (control.toggleControlAssist) {
            return control;
        }
        control.toggleAerobaticSmoke = buf.readBoolean();
        if (control.toggleAerobaticSmoke) {
            control.aerobaticSmokeR = buf.readInt();
            control.aerobaticSmokeG = buf.readInt();
            control.aerobaticSmokeB = buf.readInt();
            return control;
        }
        control.togglePartUnitState = buf.readBoolean();
        if (control.togglePartUnitState) {
            control.partUnitIndex = buf.readInt();
            return control;
        }
        control.lockEntity = buf.readBoolean();
        if (control.lockEntity) {
            control.lockedEntityId = buf.readInt();
            return control;
        }
        control.partUnitIndex = buf.readInt();
        control.shoot = buf.readBoolean();
        if (control.shoot) {
            int ammoCount = buf.readInt();
            for (int index = 0; index < ammoCount; index += 1) {
                AimContext aimContext = new AimContext();
                aimContext.from = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
                aimContext.direction = new Vec2(buf.readFloat(), buf.readFloat());
                aimContext.position = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
                control.aimContexts.add(aimContext);
            }
            control.weaponIndex = buf.readInt();
        } else {
            control.xAimRot = buf.readFloat();
            control.yAimRot = buf.readFloat();
        }
        return control;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(vehicleEntityId);
        buf.writeBoolean(openInventory);
        if (openInventory) {
            return;
        }
        buf.writeBoolean(leaveVehicle);
        if (leaveVehicle) {
            return;
        }
        buf.writeByte(gearShift);
        if (gearShift != 0) {
            return;
        }
        buf.writeBoolean(toggleEngine);
        if (toggleEngine) {
            return;
        }
        buf.writeBoolean(hornOn != null);
        if (hornOn != null) {
            buf.writeBoolean(hornOn);
            return;
        }
        buf.writeBoolean(lightGroup != null);
        if (lightGroup != null) {
            buf.writeUtf(lightGroup);
            return;
        }
        buf.writeBoolean(toggleLandingGear);
        if (toggleLandingGear) {
            return;
        }
        buf.writeBoolean(toggleAirbrake);
        if (toggleAirbrake) {
            return;
        }
        buf.writeBoolean(toggleControlAssist);
        if (toggleControlAssist) {
            return;
        }
        buf.writeBoolean(toggleAerobaticSmoke);
        if (toggleAerobaticSmoke) {
            buf.writeInt(aerobaticSmokeR);
            buf.writeInt(aerobaticSmokeG);
            buf.writeInt(aerobaticSmokeB);
            return;
        }
        buf.writeBoolean(togglePartUnitState);
        if (togglePartUnitState) {
            buf.writeInt(partUnitIndex);
            return;
        }
        buf.writeBoolean(lockEntity);
        if (lockEntity) {
            buf.writeInt(lockedEntityId);
            return;
        }
        buf.writeInt(partUnitIndex);
        buf.writeBoolean(shoot);
        if (shoot) {
            int ammoCount = aimContexts.size();
            buf.writeInt(ammoCount);
            for (int index = 0; index < ammoCount; index += 1) {
                AimContext aimContext = aimContexts.get(index);
                buf.writeFloat((float) aimContext.from.x);
                buf.writeFloat((float) aimContext.from.y);
                buf.writeFloat((float) aimContext.from.z);
                buf.writeFloat(aimContext.direction.x);
                buf.writeFloat(aimContext.direction.y);
                buf.writeFloat((float) aimContext.position.x);
                buf.writeFloat((float) aimContext.position.y);
                buf.writeFloat((float) aimContext.position.z);
            }
            buf.writeInt(weaponIndex);
        } else {
            buf.writeFloat(xAimRot);
            buf.writeFloat(yAimRot);
        }
    }

    public static void onClientMessageReceived(ClientVehicleAction message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context context = ctxSupplier.get();
        context.setPacketHandled(true);
        ctxSupplier.get().enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            if (message.openInventory) {
                if (!player.isPassenger() && !player.isSpectator()
                        && ProjectileUtil.getHitResultOnViewVector(player, Entity::isPickable, player.getEntityReach()) instanceof EntityHitResult hit
                        && hit.getEntity() instanceof AbstractVehicle vehicle) {
                    vehicle.openCustomInventoryScreen(player);
                }
                return;
            }
            Level level = player.level();
            Entity entity = level.getEntity(message.vehicleEntityId);
            if (!(entity instanceof AbstractVehicle vehicle)) {
                return;
            }
            if (message.gearShift != 0) {
                if (vehicle.getDriver() == player && (message.gearShift == 1 || message.gearShift == -1)) {
                    vehicle.shiftGear(message.gearShift == 1);
                }
            } else if (message.togglePartUnitState) {
                if (vehicle.getPartUnit(message.partUnitIndex).orElse(null) instanceof SwitchableUnit<?> switchableUnit) {
                    if (switchableUnit instanceof LightUnit light
                            && (!light.getData().isManuallyControlled() || !vehicle.canControlLights(player))) {
                        return;
                    }
                    switchableUnit.setOn(!switchableUnit.isOn());
                }
            } else if (message.leaveVehicle || message.toggleEngine || message.hornOn != null || message.lightGroup != null || message.toggleLandingGear
                    || message.toggleAirbrake || message.toggleControlAssist || message.toggleAerobaticSmoke || message.lockEntity) {
                vehicle.onClientVehicleAction(message, player);
            } else if (message.partUnitIndex < vehicle.getPartUnits().size()) {
                vehicle.getPartUnits().get(message.partUnitIndex).onClientMessageReceived(message, player);
            }
        });
    }

}

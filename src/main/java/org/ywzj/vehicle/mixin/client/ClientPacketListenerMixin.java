package org.ywzj.vehicle.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void ywzj_vehicle$onTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        VehicleSupport.onTeleport(minecraft.player);
    }

    @WrapWithCondition(
            method = "handleSetEntityPassengersPacket",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;setOverlayMessage(Lnet/minecraft/network/chat/Component;Z)V"
            ),
            require = 0,
            expect = 0
    )
    private boolean ywzj_vehicle$showMountMessage(Gui gui, Component message, boolean animateColor,
                                                  ClientboundSetPassengersPacket packet) {
        return !ywzj_vehicle$isVehicleMountHint(message, packet);
    }

    @WrapWithCondition(
            method = "handleSetEntityPassengersPacket",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/GameNarrator;sayNow(Lnet/minecraft/network/chat/Component;)V"
            ),
            require = 0,
            expect = 0
    )
    private boolean ywzj_vehicle$narrateMountMessage(GameNarrator narrator, Component message,
                                                     ClientboundSetPassengersPacket packet) {
        return !ywzj_vehicle$isVehicleMountHint(message, packet);
    }

    @Unique
    private boolean ywzj_vehicle$isVehicleMountHint(Component message, ClientboundSetPassengersPacket packet) {
        return message.getContents() instanceof TranslatableContents contents
                && "mount.onboard".equals(contents.getKey())
                && this.minecraft.level.getEntity(packet.getVehicle()) instanceof AbstractVehicle;
    }

}

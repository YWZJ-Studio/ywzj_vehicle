package org.ywzj.vehicle.item;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.ywzj.vehicle.client.screen.VehicleModdingToolScreen;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

public class ModdingToolItem extends VehicleItem {

    public ModdingToolItem(Properties pProperties) {
        super(pProperties);
    }

    @Override
    public InteractionResult interactEntity(ItemStack stack, Player player, Entity target, InteractionHand pHand) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide()) {
            if (pHand == InteractionHand.MAIN_HAND) {
                if (target instanceof AbstractVehicle vehicle) {
                    openScreen(vehicle);
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    // 仅客户端使用。
    public void openScreen(AbstractVehicle vehicle) {
        Minecraft.getInstance().gui.setScreen(new VehicleModdingToolScreen(vehicle));
    }

}

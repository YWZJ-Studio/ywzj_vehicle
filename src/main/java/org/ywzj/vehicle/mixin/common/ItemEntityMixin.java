package org.ywzj.vehicle.mixin.common;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.InvWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

@Mixin(ItemEntity.class)
public class ItemEntityMixin {

    @WrapOperation(
            method = "playerTouch",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z")
    )
    private boolean pickupItem(Inventory inventory, ItemStack stack, Operation<Boolean> original) {
        if (inventory.player.getVehicle() instanceof AbstractVehicle vehicle && vehicle.hasContainer()) {
            int count = stack.getCount();
            ItemStack remaining = ItemHandlerHelper.insertItemStacked(new InvWrapper(vehicle), stack.copy(), false);
            stack.setCount(remaining.getCount());
            return stack.isEmpty() || original.call(inventory, stack) || stack.getCount() < count;
        }
        return original.call(inventory, stack);
    }

}

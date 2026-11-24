package org.ywzj.vehicle.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.ItemAccessFluidHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.all.AllDataComponents;
import org.ywzj.vehicle.all.AllFluids;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

public class FuelTankItem extends VehicleItem {

    public FuelTankItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactEntity(ItemStack stack, Player player, Entity target, InteractionHand hand) {
        if (!player.level().isClientSide() && hand == InteractionHand.MAIN_HAND && target instanceof AbstractVehicle vehicle) {
            int amount = stack.getMaxDamage() - stack.getDamageValue();
            remain(stack, (int) vehicle.addEnergy(amount));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    public void remain(ItemStack stack, int amount) {
        stack.setDamageValue(stack.getMaxDamage() - amount);
        FluidResource fluid = FluidResource.of(stack.getOrDefault(AllDataComponents.FLUID, SimpleFluidContent.EMPTY).copy());
        if (fluid.isEmpty()) {
            fluid = FluidResource.of(AllFluids.FUEL_SOURCE.get());
        }
        stack.set(AllDataComponents.FLUID, SimpleFluidContent.copyOf(fluid.toStack(amount)));
    }

    public static class FuelTankFluidHandler extends ItemAccessFluidHandler {

        public FuelTankFluidHandler(ItemAccess access, int capacity) {
            super(access, AllDataComponents.FLUID.get(), capacity);
        }

        @Override
        protected FluidResource getResourceFrom(ItemResource resource, int index) {
            if (!resource.is(validItem) || getAmountFrom(resource, index) == 0) {
                return FluidResource.EMPTY;
            }
            FluidResource fluid = super.getResourceFrom(resource, index);
            return fluid.isEmpty() ? FluidResource.of(AllFluids.FUEL_SOURCE.get()) : fluid;
        }

        @Override
        protected int getAmountFrom(ItemResource resource, int index) {
            return resource.is(validItem) ? Math.max(0, capacity - resource.getOrDefault(DataComponents.DAMAGE, 0)) : 0;
        }

        @Override
        protected ItemResource update(ItemResource resource, int index, FluidResource fluid, int amount) {
            // 流体量和耐久在同一事务内更新，事务回滚时二者也同时恢复。
            return super.update(resource, index, fluid, amount).with(DataComponents.DAMAGE, capacity - amount);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            String id = BuiltInRegistries.FLUID.getKey(resource.getFluid()).toString();
            return super.isValid(index, resource) && AllConfigs.common.fuelNameWhiteList.get().stream().anyMatch(id::contains);
        }

    }

}

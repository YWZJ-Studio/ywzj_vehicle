package org.ywzj.vehicle.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.all.AllFluids;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

public class FuelTankItem extends VehicleItem {

    public static final int CAPACITY = 125;

    public FuelTankItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactEntity(ItemStack itemStack, Player player, Entity target, InteractionHand pHand) {
        if (!player.level().isClientSide) {
            if (pHand == InteractionHand.MAIN_HAND) {
                if (target instanceof AbstractVehicle vehicle) {
                    ItemStack fuelTankItemStack = player.getItemInHand(pHand);
                    int amount = fuelTankItemStack.getMaxDamage() - fuelTankItemStack.getDamageValue();
                    int remaining = (int) vehicle.addEnergy(amount);
                    ((FuelTankItem) AllItems.FUEL_TANK.get()).remain(fuelTankItemStack, remaining);
                    if (remaining < amount) {
                        player.level().playSound(null, player, SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                    return InteractionResult.sidedSuccess(player.level().isClientSide);
                }
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        Fluid fluid = AllFluids.FUEL_SOURCE.get();
        if (stack.hasTag() && stack.getTag().contains("Fluid")) {
            ResourceLocation fluidId = YwzjVehicle.resourceLocation(stack.getTag().getCompound("Fluid").getString("FluidName"));
            fluid = ForgeRegistries.FLUIDS.getValue(fluidId);
            if (fluid == null) {
                fluid = AllFluids.FUEL_SOURCE.get();
            }
        }
        int capacity = stack.getMaxDamage();
        int amount = capacity - stack.getDamageValue();
        return new FluidHandler(stack, capacity, amount, fluid);
    }

    public void remain(ItemStack stack, int amount) {
        super.setDamage(stack, stack.getMaxDamage() - amount);
        stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM)
                .ifPresent(handler -> {
                    if (handler instanceof FluidHandler fluidHandler) {
                        fluidHandler.syncFluidWithDamage();
                    }
                });
    }

    public static class FluidHandler extends FluidHandlerItemStack {

        private final int capacity;

        public FluidHandler(ItemStack container, int capacity, int amount, Fluid fluid) {
            super(container, capacity);
            this.capacity = capacity;
            this.setFluid(new FluidStack(fluid, amount));
        }

        @Override
        public boolean canFillFluidType(FluidStack fluid) {
            String name = fluid.getFluid().getFluidType().toString();
            return AllConfigs.common.fuelNameWhiteList.get().stream().anyMatch(name::contains);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            int filled = super.fill(resource, action);
            if (action.execute()) syncDamageWithFluid();
            return filled;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            FluidStack drained = super.drain(maxDrain, action);
            if (action.execute()) syncDamageWithFluid();
            return drained;
        }

        private void syncDamageWithFluid() {
            if (container.isEmpty() || !container.isDamageableItem()) {
                return;
            }
            FluidStack fluid = getFluid();
            int maxDamage = container.getMaxDamage();
            float fillRatio = (float) fluid.getAmount() / capacity;
            int damage = Math.round((1.0f - fillRatio) * maxDamage);
            container.setDamageValue(Math.min(Math.max(damage, 0), maxDamage));
        }

        public void syncFluidWithDamage() {
            if (container.isEmpty() || !container.isDamageableItem()) {
                return;
            }
            int damage = container.getDamageValue();
            int maxDamage = container.getMaxDamage();
            float fillRatio = 1.0f - (float) damage / maxDamage;
            FluidStack current = getFluid();
            if (!current.isEmpty()) {
                int newAmount = Math.round(capacity * fillRatio);
                current.setAmount(newAmount);
                setFluid(current);
            }
        }

    }

}

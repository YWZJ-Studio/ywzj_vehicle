package org.ywzj.vehicle.all;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.ywzj.vehicle.YwzjVehicle;

public class AllFluids {

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, YwzjVehicle.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, YwzjVehicle.MOD_ID);
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, YwzjVehicle.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, YwzjVehicle.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> FUEL_FLUID_TYPE = FLUID_TYPES.register("fuel", () ->
            new FluidType(FluidType.Properties.create()
                    .descriptionId("block." + YwzjVehicle.MOD_ID + ".fuel")
                    .fallDistanceModifier(0F)
                    .canExtinguish(false)
                    .canSwim(false)
                    .canPushEntity(true)
                    .density(900)
                    .viscosity(1200)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));

    public static final DeferredHolder<Fluid, FlowingFluid> FUEL_SOURCE = FLUIDS.register("fuel", () ->
            new BaseFlowingFluid.Source(AllFluids.FUEL_PROPERTIES));
    public static final DeferredHolder<Fluid, FlowingFluid> FUEL_FLOWING = FLUIDS.register("fuel_flowing", () ->
            new BaseFlowingFluid.Flowing(AllFluids.FUEL_PROPERTIES));
    public static final DeferredHolder<Block, LiquidBlock> FUEL_BLOCK = BLOCKS.register("fuel_block", () ->
            new LiquidBlock(FUEL_SOURCE.get(), BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, YwzjVehicle.modLocation("fuel_block"))).mapColor(MapColor.COLOR_YELLOW).noCollision().strength(100.0F).pushReaction(PushReaction.POPPED).noLootTable()));
    public static final DeferredHolder<Item, Item> FUEL_BUCKET = ITEMS.register("fuel_bucket", () ->
            new BucketItem(FUEL_SOURCE.get(), new Item.Properties().setId(ResourceKey.create(Registries.ITEM, YwzjVehicle.modLocation("fuel_bucket"))).craftRemainder(Items.BUCKET).stacksTo(1)));

    private static final BaseFlowingFluid.Properties FUEL_PROPERTIES = new BaseFlowingFluid.Properties(
            FUEL_FLUID_TYPE, FUEL_SOURCE, FUEL_FLOWING)
            .slopeFindDistance(2)
            .levelDecreasePerBlock(1)
            .block(FUEL_BLOCK)
            .bucket(FUEL_BUCKET);

    public static void register(IEventBus eventBus) {
        FLUID_TYPES.register(eventBus);
        FLUIDS.register(eventBus);
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
    }

}

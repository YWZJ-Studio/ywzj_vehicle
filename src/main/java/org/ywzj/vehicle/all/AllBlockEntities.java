package org.ywzj.vehicle.all;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.blockentity.FigureBoxBlockEntity;
import org.ywzj.vehicle.blockentity.GasStationBlockEntity;
import org.ywzj.vehicle.blockentity.MachineMaxBlockEntity;


public class AllBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, YwzjVehicle.MOD_ID);

    public static final RegistryObject<BlockEntityType<FigureBoxBlockEntity>> FIGURE_BOX_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("figure_box_block_entity", () ->
                    BlockEntityType.Builder.of(FigureBoxBlockEntity::new, AllBlocks.FIGURE_BOX_BLOCK.get()).build(null));

    public static final RegistryObject<BlockEntityType<MachineMaxBlockEntity>> MACHINE_MAX_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("machine_max_block_entity", () ->
                    BlockEntityType.Builder.of(MachineMaxBlockEntity::new, AllBlocks.MACHINE_MAX_BLOCK.get()).build(null));

    public static final RegistryObject<BlockEntityType<GasStationBlockEntity>> GAS_STATION_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("gas_station_block_entity", () ->
                    BlockEntityType.Builder.of(GasStationBlockEntity::new, AllBlocks.GAS_STATION_BLOCK.get()).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }

}

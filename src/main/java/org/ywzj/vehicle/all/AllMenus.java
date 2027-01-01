package org.ywzj.vehicle.all;

import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.menu.GasStationMenu;
import org.ywzj.vehicle.menu.VehicleContainerMenu;

public class AllMenus {

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, YwzjVehicle.MOD_ID);

    public static final RegistryObject<MenuType<VehicleContainerMenu>> VEHICLE_CONTAINER =
            MENUS.register("vehicle_container", () -> IForgeMenuType.create(VehicleContainerMenu::new));

    public static final RegistryObject<MenuType<GasStationMenu>> GAS_STATION =
            MENUS.register("gas_station", () -> IForgeMenuType.create(GasStationMenu::new));

    public static void register(IEventBus eventBus) {
        MENUS.register(eventBus);
    }

}

package org.ywzj.vehicle.menu;

import com.sighs.apricityui.container.SlotLayout;
import com.sighs.apricityui.container.bind.ContainerBindType;
import com.sighs.apricityui.container.datasource.ContainerDataSource;
import com.sighs.apricityui.screen.ApricityContainerMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import org.ywzj.vehicle.all.AllMenus;
import org.ywzj.vehicle.entity.ContainerCraft;

import java.util.List;
import java.util.Map;

public class VehicleContainerMenu extends ApricityContainerMenu {

    public static final String CARGO = "cargo";

    public VehicleContainerMenu(int id, Inventory inventory, FriendlyByteBuf buffer) {
        super(id, inventory, layout(buffer.readVarInt()));
    }

    public VehicleContainerMenu(int id, Inventory inventory, ContainerCraft vehicle, ServerPlayer player) {
        super(id, inventory, layout(vehicle.getContainerSize()), Map.of(CARGO, new CargoSource(vehicle)), Map.of(), player);
    }

    private static SlotLayout layout(int size) {
        return new SlotLayout("screens/vehicle_container.html", List.of(
                new SlotLayout.ContainerEntry(CARGO, ContainerBindType.ENTITY, 0, size, true),
                new SlotLayout.ContainerEntry("player", ContainerBindType.PLAYER, size, Inventory.INVENTORY_SIZE, false)
        ));
    }

    @Override
    public MenuType<?> getType() {
        return AllMenus.VEHICLE_CONTAINER.get();
    }

    private record CargoSource(ContainerCraft vehicle) implements ContainerDataSource {
        @Override
        public ContainerBindType bindType() {
            return ContainerBindType.ENTITY;
        }

        @Override
        public int capacity() {
            return vehicle.getContainerSize();
        }

        @Override
        public Slot createSlot(int slotIndex, int x, int y) {
            return new Slot(vehicle, slotIndex, x, y);
        }

        @Override
        public boolean stillValid(ServerPlayer player) {
            return vehicle.stillValid(player);
        }
    }

}

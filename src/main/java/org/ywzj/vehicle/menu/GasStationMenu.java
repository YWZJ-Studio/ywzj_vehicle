package org.ywzj.vehicle.menu;

import com.sighs.apricityui.container.SlotLayout;
import com.sighs.apricityui.container.bind.ContainerBindType;
import com.sighs.apricityui.container.datasource.ContainerDataSource;
import com.sighs.apricityui.screen.ApricityContainerMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import org.ywzj.vehicle.all.AllMenus;
import org.ywzj.vehicle.blockentity.GasStationBlockEntity;

import java.util.List;
import java.util.Map;

public class GasStationMenu extends ApricityContainerMenu {

    private static final String STORAGE = "storage";
    private static final SlotLayout LAYOUT = new SlotLayout("screens/gas_station.html", List.of(
            new SlotLayout.ContainerEntry(STORAGE, ContainerBindType.BLOCK_ENTITY, 0, GasStationBlockEntity.SIZE, true),
            new SlotLayout.ContainerEntry("player", ContainerBindType.PLAYER, GasStationBlockEntity.SIZE, Inventory.INVENTORY_SIZE, false)
    ));
    private final DataSlot radius;

    public GasStationMenu(int id, Inventory inventory, FriendlyByteBuf buffer) {
        super(id, inventory, LAYOUT);
        radius = addDataSlot(DataSlot.standalone());
        radius.set(GasStationBlockEntity.DEFAULT_RADIUS);
    }

    public GasStationMenu(int id, Inventory inventory, GasStationBlockEntity station) {
        super(id, inventory, LAYOUT, Map.of(STORAGE, new StorageSource(station)), Map.of(),
                inventory.player instanceof ServerPlayer player ? player : null);
        radius = addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return station.getRadius();
            }

            @Override
            public void set(int value) {
                station.setRadius(value);
            }
        });
    }

    @Override
    public MenuType<?> getType() {
        return AllMenus.GAS_STATION.get();
    }

    public int getCoalCount() {
        return getSlot(0).container.countItem(Items.COAL);
    }

    public int getRadius() {
        return radius.get();
    }

    @Override
    public boolean clickMenuButton(Player player, int value) {
        if (value < 1 || value > GasStationBlockEntity.MAX_RADIUS || !stillValid(player)) {
            return false;
        }
        radius.set(value);
        return true;
    }

    private record StorageSource(GasStationBlockEntity station) implements ContainerDataSource {
        @Override
        public ContainerBindType bindType() {
            return ContainerBindType.BLOCK_ENTITY;
        }

        @Override
        public int capacity() {
            return station.getContainerSize();
        }

        @Override
        public Slot createSlot(int slotIndex, int x, int y) {
            return new Slot(station, slotIndex, x, y);
        }

        @Override
        public boolean stillValid(ServerPlayer player) {
            return station.stillValid(player);
        }
    }

}

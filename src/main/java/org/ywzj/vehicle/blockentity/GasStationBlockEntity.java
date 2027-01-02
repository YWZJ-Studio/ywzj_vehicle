package org.ywzj.vehicle.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.all.AllBlockEntities;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.item.FuelTankItem;
import org.ywzj.vehicle.menu.GasStationMenu;

public class GasStationBlockEntity extends RandomizableContainerBlockEntity {

    public static final int SIZE = 27;
    public static final int DEFAULT_RADIUS = 16;
    public static final int MAX_RADIUS = 64;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int radius = DEFAULT_RADIUS;
    private int coalCount;
    private float fuel;

    public GasStationBlockEntity(BlockPos pos, BlockState state) {
        super(AllBlockEntities.GAS_STATION_BLOCK_ENTITY.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GasStationBlockEntity station) {
        if ((station.coalCount == 0 && station.fuel <= 0) || (level.getGameTime() + pos.asLong()) % 20 != 0) {
            return;
        }
        int radius = station.radius;
        Vec3 center = Vec3.atCenterOf(pos);
        AABB area = new AABB(pos).inflate(radius);
        boolean changed = false;
        for (AbstractVehicle vehicle : level.getEntitiesOfClass(AbstractVehicle.class, area)) {
            if (!vehicle.isAlive() || vehicle.isDestroyed() || vehicle.distanceToSqr(center) > radius * radius) {
                continue;
            }
            float missing = vehicle.energyInfo.energyCapacity - vehicle.getEnergy();
            if (missing <= 0) {
                continue;
            }
            // 一个煤炭折算一桶燃油，补满后的余量留给下一辆车
            if (station.fuel < missing) {
                int needed = Mth.ceil((missing - station.fuel) / FuelTankItem.CAPACITY);
                int consumed = ContainerHelper.clearOrCountMatchingItems(station, stack -> stack.is(Items.COAL), needed, false);
                station.fuel += consumed * FuelTankItem.CAPACITY;
            }
            if (station.fuel <= 0) {
                break;
            }
            station.fuel = vehicle.addEnergy(station.fuel);
            changed = true;
        }
        if (changed) {
            station.setChanged();
            level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }

    public int getCoalCount() {
        return coalCount;
    }

    public int getRadius() {
        return radius;
    }

    public void setRadius(int radius) {
        this.radius = Mth.clamp(radius, 1, MAX_RADIUS);
        setChanged();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide) {
            int count = countItem(Items.COAL);
            if (coalCount != count) {
                coalCount = count;
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new GasStationMenu(id, inventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items);
        tag.putInt("radius", radius);
        tag.putFloat("fuel", fuel);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.clear();
        ContainerHelper.loadAllItems(tag, items);
        radius = tag.contains("radius") ? Mth.clamp(tag.getInt("radius"), 1, MAX_RADIUS) : DEFAULT_RADIUS;
        fuel = tag.getFloat("fuel");
        coalCount = tag.contains("coalCount") ? tag.getInt("coalCount") : countItem(Items.COAL);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("coalCount", coalCount);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0, 1, 0);
    }

}

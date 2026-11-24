package org.ywzj.vehicle.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllBlockEntities;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.NbtUtil;

import static org.ywzj.vehicle.item.FigureBoxItem.ENTITY_DATA;
import static org.ywzj.vehicle.item.FigureBoxItem.ENTITY_TYPE;

public class FigureBoxBlockEntity extends BlockEntity {

    private Entity entity;
    private String entityType;
    private CompoundTag entityData;
    public boolean open;
    public float scale = 1f;
    public float xShift;
    public float yShift;
    public float zShift;
    public float xRot;
    public float yRot;
    public float zRot;

    public FigureBoxBlockEntity(BlockPos pos, BlockState state) {
        super(AllBlockEntities.FIGURE_BOX_BLOCK_ENTITY.get(), pos, state);
    }

    public Entity getEntity() {
        return entity;
    }

    public void setEntity(Entity entity) {
        this.entity = entity;
        if (level != null) {
            if (level.isClientSide()) {
                if (entity instanceof AbstractVehicle vehicle) {
                    vehicle.initDisplayData();
                }
            } else {
                setChanged();
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
            }
        }
    }

    private void updateEntity() {
        if (level != null && entityType != null && entityData != null) {
            if (entity != null && entityType.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString())) {
                return;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(YwzjVehicle.resourceLocation(entityType));
            if (type != null) {
                Entity entity = type.create(level, EntitySpawnReason.LOAD);
                NbtUtil.loadEntity(entity, entityData);
                setEntity(entity);
                if (entity instanceof AbstractVehicle vehicle) {
                    vehicle.initData();
                }
            }
        }
    }

    @Override
    public void saveAdditional(ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        super.saveAdditional(output);
        if (entity != null) {
            CompoundTag entityData = new CompoundTag();
            NbtUtil.saveEntity(entity, entityData);
            tag.putString(ENTITY_TYPE, EntityType.getKey(entity.getType()).toString());
            tag.put(ENTITY_DATA, entityData);
        }
        tag.putBoolean("open", open);
        tag.putFloat("scale", scale);
        tag.putFloat("xShift", xShift);
        tag.putFloat("yShift", yShift);
        tag.putFloat("zShift", zShift);
        tag.putFloat("xRot", xRot);
        tag.putFloat("yRot", yRot);
        tag.putFloat("zRot", zRot);
        output.store(tag);
    }

    @Override
    public void loadAdditional(ValueInput input) {
        CompoundTag tag = NbtUtil.read(input);
        super.loadAdditional(input);
        if (tag.contains(ENTITY_TYPE) && tag.contains(ENTITY_DATA)) {
            entityType = tag.getStringOr(ENTITY_TYPE, "");
            entityData = tag.getCompoundOrEmpty(ENTITY_DATA);
        }
        open = tag.getBooleanOr("open", false);
        scale = tag.getFloatOr("scale", 0F);
        xShift = tag.getFloatOr("xShift", 0F);
        yShift = tag.getFloatOr("yShift", 0F);
        zShift = tag.getFloatOr("zShift", 0F);
        xRot = tag.getFloatOr("xRot", 0F);
        yRot = tag.getFloatOr("yRot", 0F);
        zRot = tag.getFloatOr("zRot", 0F);
        updateEntity();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        updateEntity();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public void handleUpdateTag(ValueInput input) {
        loadAdditional(input);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ValueInput input) {
        handleUpdateTag(input);
    }

}

package org.ywzj.vehicle.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllBlocks;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.block.FigureBoxBlock;
import org.ywzj.vehicle.blockentity.FigureBoxBlockEntity;
import org.ywzj.vehicle.blockentity.MachineMaxBlockEntity;
import org.ywzj.vehicle.entity.misc.FakePlayer;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.NbtUtil;

import java.util.List;
import java.util.function.Consumer;

public class FigureBoxItem extends VehicleItem {

    public static final String ENTITY_TYPE = "entityId";
    public static final String ENTITY_DATA = "entityData";
    private static final String DISPLAY_DATA = "figureBoxDisplay";
    private static final String OPEN = "open";
    private static final String SCALE = "scale";
    private static final String X_SHIFT = "xShift";
    private static final String Y_SHIFT = "yShift";
    private static final String Z_SHIFT = "zShift";
    private static final String X_ROT = "xRot";
    private static final String Y_ROT = "yRot";
    private static final String Z_ROT = "zRot";

    public FigureBoxItem(Properties pProperties) {
        super(pProperties);
    }

    public static void saveDisplayData(CompoundTag itemTag, FigureBoxBlockEntity figureBox) {
        CompoundTag displayData = new CompoundTag();
        displayData.putBoolean(OPEN, figureBox.open);
        displayData.putFloat(SCALE, figureBox.scale);
        displayData.putFloat(X_SHIFT, figureBox.xShift);
        displayData.putFloat(Y_SHIFT, figureBox.yShift);
        displayData.putFloat(Z_SHIFT, figureBox.zShift);
        displayData.putFloat(X_ROT, figureBox.xRot);
        displayData.putFloat(Y_ROT, figureBox.yRot);
        displayData.putFloat(Z_ROT, figureBox.zRot);
        itemTag.put(DISPLAY_DATA, displayData);
    }

    public static void loadDisplayData(CompoundTag itemTag, FigureBoxBlockEntity figureBox) {
        if (!itemTag.contains(DISPLAY_DATA)) {
            return;
        }
        CompoundTag displayData = itemTag.getCompoundOrEmpty(DISPLAY_DATA);
        figureBox.open = displayData.getBooleanOr(OPEN, false);
        figureBox.scale = displayData.getFloatOr(SCALE, 0F);
        figureBox.xShift = displayData.getFloatOr(X_SHIFT, 0F);
        figureBox.yShift = displayData.getFloatOr(Y_SHIFT, 0F);
        figureBox.zShift = displayData.getFloatOr(Z_SHIFT, 0F);
        figureBox.xRot = displayData.getFloatOr(X_ROT, 0F);
        figureBox.yRot = displayData.getFloatOr(Y_ROT, 0F);
        figureBox.zRot = displayData.getFloatOr(Z_ROT, 0F);
    }

    public static InteractionResult capture(ItemStack itemStack, Player player, Entity target) {
        CompoundTag tag = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.contains(ENTITY_DATA)) {
            player.sendOverlayMessage(Component.translatable("tips.figure_box_has_entity"));
            return InteractionResult.FAIL;
        }
        CompoundTag entityData = new CompoundTag();
        NbtUtil.saveEntity(target, entityData);
        entityData.remove("Passengers");
        tag.put(ENTITY_DATA, entityData);
        tag.putString(ENTITY_TYPE, EntityType.getKey(target.getType()).toString());
        itemStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        target.discard();
        player.level().playSound(null, player.blockPosition(), SoundEvents.SHULKER_BOX_CLOSE, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.sendOverlayMessage(Component.translatable("tips.figure_box_entity_saved"));
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult interactEntity(ItemStack itemStack, Player player, Entity target, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || target instanceof Player || target instanceof FakePlayer) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (AllConfigs.common.figureBoxOnlyCaptureVehicle.get() && !(target instanceof AbstractVehicle)) {
            return InteractionResult.PASS;
        }
        if (target instanceof AbstractVehicle vehicle
                && vehicle.getPassengers().stream().anyMatch(entity -> entity instanceof Player)) {
            return InteractionResult.PASS;
        }
        String entityId = EntityType.getKey(target.getType()).toString();
        if (AllConfigs.figureBoxCaptureBlacklist.contains(entityId)) {
            return InteractionResult.PASS;
        }
        return capture(itemStack, player, target);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack itemStack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        HitResult hitResult = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hitResult.getType() != HitResult.Type.BLOCK) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BlockPos hitPos = ((BlockHitResult) hitResult).getBlockPos();
        CompoundTag tag = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains(ENTITY_DATA)) {
            // 若右击打印机方块
            if (level.getBlockEntity(hitPos) instanceof MachineMaxBlockEntity machineMaxBlockEntity) {
                if (machineMaxBlockEntity.hasProduct()) {
                    AbstractVehicle vehicle = machineMaxBlockEntity.takeProduct();
                    CompoundTag entityData = new CompoundTag();
                    NbtUtil.saveEntity(vehicle, entityData);
                    tag.put(ENTITY_DATA, entityData);
                    tag.putString(ENTITY_TYPE, EntityType.getKey(vehicle.getType()).toString());
                    itemStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                    player.level().playSound(null, player.blockPosition(), SoundEvents.SHULKER_BOX_CLOSE, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.sendOverlayMessage(Component.translatable("tips.figure_box_entity_saved"));
                    return InteractionResult.SUCCESS;
                }
            }
            // 尝试抓取地面掉落物
            AABB searchArea = new AABB(hitPos).inflate(1.0D);
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, searchArea);
            if (items.isEmpty()) {
                player.sendOverlayMessage(Component.translatable("tips.figure_box_empty"));
                return InteractionResult.FAIL;
            }
            return capture(itemStack, player, items.get(0));
        }
        String entityType = tag.getStringOr(ENTITY_TYPE, "");
        CompoundTag entityData = tag.getCompoundOrEmpty(ENTITY_DATA);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(YwzjVehicle.resourceLocation(entityType));
        if (type != null) {
            Entity entity = type.create(level, EntitySpawnReason.LOAD);
            if (entity != null) {
                NbtUtil.loadEntity(entity, entityData);
                if (player.isShiftKeyDown()) {
                    // 放置手办盒
                    BlockPos pos = hitPos.above();
                    BlockState blockState = level.getBlockState(pos);
                    if (blockState.canBeReplaced()) {
                        level.setBlock(pos, AllBlocks.FIGURE_BOX_BLOCK.get().defaultBlockState()
                                .setValue(FigureBoxBlock.FACING, Direction.fromYRot(player.getYRot()).getOpposite()), 1);
                        BlockEntity blockEntity = level.getBlockEntity(pos);
                        if (blockEntity instanceof FigureBoxBlockEntity figureBoxBlockEntity) {
                            figureBoxBlockEntity.setEntity(entity);
                            loadDisplayData(tag, figureBoxBlockEntity);
                            figureBoxBlockEntity.setChanged();
                            level.setBlockAndUpdate(pos, figureBoxBlockEntity.getBlockState()
                                    .setValue(FigureBoxBlock.OPEN, figureBoxBlockEntity.open));
                            itemStack.shrink(1);
                            return InteractionResult.SUCCESS;
                        }
                    }
                    player.sendOverlayMessage(Component.translatable("tips.figure_box_place_failed"));
                    return InteractionResult.FAIL;
                }
                // 释放内容物
                Vec3 position = hitResult.getLocation();
                entity.snapTo(position.x, position.y, position.z, player.getYRot(), 0);
                if (level.addFreshEntity(entity)) {
                    tag.remove(ENTITY_DATA);
                    tag.remove(ENTITY_TYPE);
                    itemStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                    level.playSound(null, player.blockPosition(), SoundEvents.SHULKER_BOX_OPEN, SoundSource.PLAYERS, 1.0F, 1.0F);
                    player.sendOverlayMessage(Component.translatable("tips.figure_box_release_entity"));
                    return InteractionResult.SUCCESS;
                }
            }
        }
        player.sendOverlayMessage(Component.translatable("tips.figure_box_entity_generate_failed"));
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack itemStack, Item.TooltipContext level, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        if (itemStack.has(DataComponents.CUSTOM_DATA) && itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().contains(ENTITY_TYPE)) {
            tooltip.accept(Component.translatable("tips.figure_box_with_entity").append(itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr(ENTITY_TYPE, "")));
        }
    }

}

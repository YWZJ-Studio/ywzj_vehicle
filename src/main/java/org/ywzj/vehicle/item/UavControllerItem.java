package org.ywzj.vehicle.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

import java.util.UUID;
import java.util.function.Consumer;

public class UavControllerItem extends VehicleItem {

    private static final String UAV_UUID = "uavUUID";
    private static final String UAV_X = "uavX";
    private static final String UAV_Y = "uavY";
    private static final String UAV_Z = "uavZ";

    public UavControllerItem(Properties pProperties) {
        super(pProperties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand pHand) {
        ItemStack uavControllerItemStack = player.getItemInHand(pHand);
        if (!level.isClientSide() && pHand == InteractionHand.MAIN_HAND) {
            ServerLevel serverLevel = (ServerLevel) level;
            CompoundTag tag = uavControllerItemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (tag.contains(UAV_UUID)) {
                UUID uavUUID = tag.read(UAV_UUID, UUIDUtil.CODEC).orElseThrow();
                Entity entity = serverLevel.getEntity(uavUUID);
                if (entity instanceof AbstractVehicle vehicle && vehicle.uav && !vehicle.isDestroyed()) {
                    player.startRiding(vehicle);
                } else if (tag.contains(UAV_X)) {
                    ChunkPos chunkpos = SectionPos.of(BlockPos.containing(new Vec3(tag.getDoubleOr(UAV_X, 0D), tag.getDoubleOr(UAV_Y, 0D), tag.getDoubleOr(UAV_Z, 0D)))).chunk();
                    serverLevel.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunkpos, 3);
                    player.sendOverlayMessage(Component.translatable("tips.uav_controller.reconnect"));
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult interactEntity(ItemStack stack, Player player, Entity target, InteractionHand pHand) {
        if (!player.level().isClientSide()) {
            if (pHand == InteractionHand.MAIN_HAND) {
                if (target instanceof AbstractVehicle vehicle && vehicle.uav && !vehicle.isDestroyed()) {
                    ItemStack uavControllerItemStack = player.getItemInHand(pHand);
                    CompoundTag tag = uavControllerItemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                    tag.store(UAV_UUID, UUIDUtil.CODEC, vehicle.getUUID());
                    uavControllerItemStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                    player.sendOverlayMessage(Component.translatable("tips.uav_controller.paired"));
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack pStack, ServerLevel pLevel, Entity pEntity, EquipmentSlot slot) {
        if (!pLevel.isClientSide() && pLevel.getGameTime() % 10 == 0) {
            CompoundTag tag = pStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (tag.contains(UAV_UUID)) {
                UUID uavUUID = tag.read(UAV_UUID, UUIDUtil.CODEC).orElseThrow();
                ServerLevel serverLevel = (ServerLevel) pLevel;
                if (serverLevel.getEntity(uavUUID) instanceof AbstractVehicle vehicle && !vehicle.isRemoved()) {
                    tag.putDouble(UAV_X, vehicle.getX());
                    tag.putDouble(UAV_Y, vehicle.getY());
                    tag.putDouble(UAV_Z, vehicle.getZ());
                    pStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                }
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack pStack, Item.TooltipContext pContext, TooltipDisplay display, Consumer<Component> pTooltipComponents, TooltipFlag pIsAdvanced) {
        CompoundTag tag = pStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.contains(UAV_UUID)) {
            pTooltipComponents.accept(Component.translatable("tips.uav_controller", tag.read(UAV_UUID, UUIDUtil.CODEC).orElseThrow()).withStyle(ChatFormatting.GRAY));
            if (tag.contains(UAV_X)) {
                String posStr = String.format("%.1f, %.1f, %.1f", tag.getDoubleOr(UAV_X, 0D), tag.getDoubleOr(UAV_Y, 0D), tag.getDoubleOr(UAV_Z, 0D));
                pTooltipComponents.accept(Component.translatable("tips.uav_controller.uav_at", posStr).withStyle(ChatFormatting.AQUA));
            }
        }
        super.appendHoverText(pStack, pContext, display, pTooltipComponents, pIsAdvanced);
    }

}

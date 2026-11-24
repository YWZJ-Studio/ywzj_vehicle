package org.ywzj.vehicle.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.all.AllSounds;
import org.ywzj.vehicle.entity.misc.ParagliderCanopy;

import java.util.function.Consumer;

@EventBusSubscriber
public class ParachutePackItem extends Item {

    private static final String OPEN_TAG = "ParachutePackOpen";
    private static final String CANOPY_ID_TAG = "ParachutePackCanopyId";
    private static final double MIN_OPEN_DESCENT_SPEED = 0.5;
    private static final double OPEN_VERTICAL_SPEED = -0.05;
    private static final double GLIDE_RATIO = 1.5;
    private static final double MAX_HORIZONTAL_SPEED = 0.6;
    private static final double INERTIA = 0.1;

    public ParachutePackItem(Properties properties) {
        super(properties.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST)
                .setEquipSound(SoundEvents.ARMOR_EQUIP_LEATHER)
                .setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, YwzjVehicle.modLocation("parachute_pack")))
                .setDamageOnHurt(false).build()).repairable(ItemTags.WOOL));
    }

    public static boolean canOpen(LivingEntity entity) {
        ItemStack stack = entity.getItemBySlot(EquipmentSlot.CHEST);
        return stack.is(AllItems.PARACHUTE_PACK.get())
                && stack.getDamageValue() == 0
                && !isOpen(stack)
                && !entity.onGround()
                && !entity.isInWater()
                && !entity.isPassenger()
                && entity.getDeltaMovement().y <= -MIN_OPEN_DESCENT_SPEED;
    }

    public static void open(ServerPlayer player) {
        open((LivingEntity) player);
    }

    @Nullable
    public static ParagliderCanopy open(LivingEntity entity) {
        if (entity.level().isClientSide() || !canOpen(entity)) {
            return null;
        }
        ItemStack stack = entity.getItemBySlot(EquipmentSlot.CHEST);
        ParagliderCanopy canopy = new ParagliderCanopy(AllEntities.PARAGLIDER_CANOPY.get(), entity.level());
        canopy.equipWithPack(entity);
        CompoundTag tag = getCustomData(stack);
        tag.putBoolean(OPEN_TAG, true);
        tag.putInt(CANOPY_ID_TAG, canopy.getId());
        setCustomData(stack, tag);
        stack.setDamageValue(1);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(NeoForgeMod.GLIDING_FLIGHT,
                        new AttributeModifier(YwzjVehicle.modLocation("parachute_glide"), 1,
                                Operation.ADD_VALUE),
                        EquipmentSlotGroup.CHEST).build());
        if (entity instanceof ServerPlayer player) {
            player.startFallFlying();
        }
        entity.fallDistance = 0;
        entity.level().playSound(null, entity, AllSounds.PARACHUTE_OPEN.get(), SoundSource.PLAYERS, 3F, 1F);
        return canopy;
    }

    public static boolean isOpen(ItemStack stack) {
        return getCustomData(stack).getBooleanOr(OPEN_TAG, false);
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<ItemStack> onBroken) {
        return 0;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        boolean equipped = player.getItemBySlot(EquipmentSlot.CHEST) == stack;
        boolean open = isOpen(stack);
        if (!equipped || player.onGround() || player.isInWater() || player.isDeadOrDying()) {
            if (open) {
                close(stack, player, equipped && (player.onGround() || player.isInWater()));
            }
            return;
        }
        if (!open) {
            return;
        }
        Vec3 look = player.getLookAngle();
        Vec3 movement = player.getDeltaMovement();
        Vec3 horizontalLook = new Vec3(look.x, 0, look.z);
        if (horizontalLook.lengthSqr() > 1.0E-6) {
            horizontalLook = horizontalLook.normalize();
        }
        double descentSpeed = Math.max(0, -movement.y);
        double horizontalSpeed = Mth.clamp(descentSpeed * GLIDE_RATIO, 0, MAX_HORIZONTAL_SPEED);
        double verticalSpeed = movement.y < 0 ? OPEN_VERTICAL_SPEED : movement.y;
        Vec3 target = horizontalLook.scale(horizontalSpeed).add(0, verticalSpeed, 0);
        player.setDeltaMovement(movement.scale(1 - INERTIA).add(target.scale(INERTIA)));
        player.fallDistance = 0;
        player.needsSync = true;
    }

    public static void close(ItemStack stack, LivingEntity player, boolean landed) {
        if (player.level().isClientSide() || !isOpen(stack)) {
            return;
        }
        CompoundTag tag = getCustomData(stack);
        Entity canopy = player.level().getEntity(tag.getIntOr(CANOPY_ID_TAG, 0));
        if (canopy instanceof ParagliderCanopy paragliderCanopy) {
            paragliderCanopy.fallThenDiscard();
        }
        stack.remove(DataComponents.ATTRIBUTE_MODIFIERS);
        tag.remove(OPEN_TAG);
        tag.remove(CANOPY_ID_TAG);
        setCustomData(stack, tag);
        if (landed) {
            player.fallDistance = 0;
            player.level().playSound(null, player, AllSounds.PARACHUTE_DOWN.get(), SoundSource.PLAYERS, 3F, 1F);
        }
    }

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack parachutePack = event.getLeft();
        if (!parachutePack.is(AllItems.PARACHUTE_PACK.get()) || parachutePack.getDamageValue() == 0 || !event.getRight().is(ItemTags.WOOL)) {
            return;
        }
        ItemStack repaired = parachutePack.copy();
        repaired.setDamageValue(0);
        CompoundTag tag = getCustomData(repaired);
        tag.remove(OPEN_TAG);
        tag.remove(CANOPY_ID_TAG);
        setCustomData(repaired, tag);
        event.setOutput(repaired);
        event.setMaterialCost(1);
        event.setXpCost(1);
    }

    private static CompoundTag getCustomData(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void setCustomData(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

}

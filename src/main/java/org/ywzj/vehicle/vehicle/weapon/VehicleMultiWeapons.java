package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.api.custom.sync.SyncDataSerializers;
import org.ywzj.vehicle.api.event.VehicleFireEvent;
import org.ywzj.vehicle.custom.sync.PartUnitSyncData;
import org.ywzj.vehicle.custom.weapon.data.BaseVehicleWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.List;
import java.util.Optional;

public class VehicleMultiWeapons extends AbstractVehicleWeapon<BaseVehicleWeaponData> {

    private final List<AbstractVehicleWeapon<?>> subWeapons;
    private int selectedIndex = 0;

    public VehicleMultiWeapons(AbstractVehicle vehicle, WeaponUnit weaponUnit, int index,
                               List<AbstractVehicleWeapon<?>> subWeapons, String serializeId) {
        super(vehicle, weaponUnit, index, new BaseVehicleWeaponData(), serializeId);
        this.subWeapons = subWeapons;
    }

    public AbstractVehicleWeapon<?> getSelectedWeapon() {
        return subWeapons.get(selectedIndex);
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void setSelectedIndex(int selectedIndex) {
        this.selectedIndex = selectedIndex;
    }

    public List<AbstractVehicleWeapon<?>> getSubWeapons() {
        return subWeapons;
    }

    @Override
    public void defineSyncData(PartUnitSyncData syncData) {
        syncData.define(
                SyncDataSerializers.INT,
                this::setSelectedIndex,
                this::getSelectedIndex,
                selectedIndex
        );
        for (AbstractVehicleWeapon<?> subWeapon : subWeapons) {
            subWeapon.defineSyncData(syncData);
        }
    }

    @Override
    public boolean hasSyncData() {
        return true;
    }

    @Override
    public boolean shoot(List<AimContext> aimContexts, LivingEntity shooter) {
        return getSelectedWeapon().shoot(aimContexts, shooter);
    }

    @Override
    public boolean check(List<AimContext> aimContexts, LivingEntity shooter) {
        return getSelectedWeapon().check(aimContexts, shooter);
    }

    @Override
    public void tick() {
        if (vehicle.level().isClientSide()) {
            return;
        }
        getSelectedWeapon().tick();
    }

    @Override
    // 仅客户端使用。
    public boolean doClientShoot() {
        if (!preClientShoot()) {
            return false;
        }
        AbstractVehicleWeapon<?> selected = getSelectedWeapon();
        VehicleFireEvent.Pre __fireEvent = new VehicleFireEvent.Pre(vehicle, this, Minecraft.getInstance().player);
        NeoForge.EVENT_BUS.post(__fireEvent);
        if (__fireEvent.isCanceled()) {
            return false;
        }
        if (selected.isCoolingDown() || selected.isReloading()) {
            return false;
        }
        if (!selected.hasAmmo()) {
            return false;
        }
        int partUnitIndex;
        Optional<AbstractVehicleWeapon<?>> weaponOptional = weaponUnit.getCurrentWeapon();
        if (weaponOptional.isPresent() && weaponOptional.get() == this) {
            partUnitIndex = weaponUnit.getIndex();
        } else {
            partUnitIndex = weaponUnit.getParentWeaponUnit() != null ? weaponUnit.getParentWeaponUnit().getIndex() : weaponUnit.getIndex();
        }
        List<AimContext> aimContexts = getFiringAimContexts();
        if (aimContexts.isEmpty()) {
            return false;
        }
        WeaponUnit rootParentWeaponUnit = weaponUnit.getRootParentWeaponUnit();
        List<Vec3> positions = rootParentWeaponUnit.aimContexts().stream().map(context -> context.from).toList();
        double x = positions.stream().mapToDouble(pos -> pos.x).average().orElse(0);
        double y = positions.stream().mapToDouble(pos -> pos.y).average().orElse(0);
        double z = positions.stream().mapToDouble(pos -> pos.z).average().orElse(0);
        AimContext currentAimContext = rootParentWeaponUnit.aimContext();
        Vec3 targetVec = VectorUtil.rotToVec(currentAimContext.direction.x, currentAimContext.direction.y);
        Vec3 start = new Vec3(x, y, z);
        Vec3 end = start.add(targetVec.scale(LocalVehiclePlayer.renderDistance()));
        Vec3 aimHitPosition = VectorUtil.hitPosition(LocalVehiclePlayer.instance.getPlayer(), start, end);
        aimContexts.forEach(aimContext -> {
            aimContext.from = aimContext.from.add(vehicle.getDeltaMovement());
            aimContext.position = aimHitPosition;
        });
        selected.lastShootTime = System.currentTimeMillis();
        sendShoot(vehicle, partUnitIndex, getIndex(), aimContexts);
        refreshFireLoopSound();
        return true;
    }

    @Override
    public void refreshFireLoopSound() {
        getSelectedWeapon().refreshFireLoopSound();
    }

    @Override
    public void onClientFire() {
        getSelectedWeapon().onClientFire();
    }

    @Override
    public BaseVehicleWeaponData getData() {
        return getSelectedWeapon().getData();
    }

    @Override
    public Component getDisplayName() {
        return getSelectedWeapon().getDisplayName();
    }

    @Override
    public SoundEvent getFireSound() {
        return getSelectedWeapon().getFireSound();
    }

    @Override
    public SoundEvent getFireLoopSound() {
        return getSelectedWeapon().getFireLoopSound();
    }

    @Override
    public SoundEvent getShellSound() {
        return getSelectedWeapon().getShellSound();
    }

    @Override
    public SoundEvent getReloadSound() {
        return getSelectedWeapon().getReloadSound();
    }

    @Override
    public boolean hasAmmo() {
        return getSelectedWeapon().hasAmmo();
    }

    @Override
    public int getRemainAmmo() {
        return getSelectedWeapon().getRemainAmmo();
    }

    @Override
    public int getReloadTime() {
        return getSelectedWeapon().getReloadTime();
    }

    @Override
    public boolean isCoolingDown() {
        return getSelectedWeapon().isCoolingDown();
    }

    @Override
    public boolean isReloading() {
        return getSelectedWeapon().isReloading();
    }

    @Override
    public boolean isAmmoForWeapon(ItemStack stack) {
        return getSelectedWeapon().isAmmoForWeapon(stack);
    }

    @Override
    public boolean withSeeker() {
        return getSelectedWeapon().withSeeker();
    }

    @Override
    public boolean consumeAmmo(List<AimContext> aimContexts) {
        return getSelectedWeapon().consumeAmmo(aimContexts);
    }

    @Override
    public int getMaxCapacity() {
        return getSelectedWeapon().getMaxCapacity();
    }

    @Override
    public long getShootInterval() {
        return getSelectedWeapon().getShootInterval();
    }

    @Override
    public void onSwitchTo() {
        getSelectedWeapon().onSwitchTo();
    }

    @Override
    public void onSwitchFrom() {
        getSelectedWeapon().onSwitchFrom();
    }

    public void cycleSubWeapon(boolean next) {
        AbstractVehicleWeapon<?> oldWeapon = getSelectedWeapon();
        int oldAmmo = oldWeapon.getRemainAmmo();

        if (oldWeapon.shouldUnloadOnSwitch() && oldAmmo > 0 && !vehicle.level().isClientSide()) {
            var matchingItem = oldWeapon.getData().getReload().getAmmo().items().findFirst();
            if (matchingItem.isPresent()) {
                boolean creative = false;
                for (int slot = 0; slot < vehicle.getContainerSize(); slot++) {
                    if (vehicle.getItem(slot).is(AllItems.AMMO_CREATIVE.get())) {
                        creative = true;
                        break;
                    }
                }
                if (!creative) {
                    ItemStack remaining = new ItemStack(matchingItem.get(), oldAmmo);
                    for (int slot = 0; slot < vehicle.getContainerSize() && !remaining.isEmpty(); slot++) {
                        if (!vehicle.canPlaceItem(slot, remaining)) continue;
                        ItemStack stored = vehicle.getItem(slot);
                        if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, remaining)) continue;
                        int limit = Math.min(vehicle.getMaxStackSize(), remaining.getMaxStackSize());
                        int count = Math.min(remaining.getCount(), limit - stored.getCount());
                        if (count <= 0) continue;
                        if (stored.isEmpty()) vehicle.setItem(slot, remaining.copyWithCount(count));
                        else stored.grow(count);
                        remaining.shrink(count);
                        vehicle.setChanged();
                    }
                    if (!remaining.isEmpty()) vehicle.spawnAtLocation((ServerLevel) vehicle.level(), remaining);
                }
            }
        }

        if (oldWeapon.shouldUnloadOnSwitch()) {
            oldWeapon.setRemainAmmo(0);
        }
        oldWeapon.reloadTime = 0;
        int size = subWeapons.size();
        selectedIndex = (selectedIndex + (next ? 1 : size - 1)) % size;
        if (getSelectedWeapon().shouldUnloadOnSwitch()) {
            getSelectedWeapon().setRemainAmmo(0);
        }
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SelectedIndex", selectedIndex);
        for (int i = 0; i < subWeapons.size(); i++) {
            AbstractVehicleWeapon<?> sub = subWeapons.get(i);
            String subId = sub.getSerializeId();
            if (subId != null) {
                CompoundTag subData = sub.serializeNBT(provider);
                if (!subData.isEmpty()) {
                    tag.put(subId, subData);
                }
            }
        }
        return tag;
    }

    @Override
    public void deserializeNBT(@NotNull HolderLookup.Provider provider, @NotNull CompoundTag nbt) {
        this.selectedIndex = nbt.getIntOr("SelectedIndex", 0);
        for (AbstractVehicleWeapon<?> sub : subWeapons) {
            String subId = sub.getSerializeId();
            if (subId != null && nbt.contains(subId)) {
                sub.deserializeNBT(provider, nbt.getCompoundOrEmpty(subId));
            }
        }
    }

}

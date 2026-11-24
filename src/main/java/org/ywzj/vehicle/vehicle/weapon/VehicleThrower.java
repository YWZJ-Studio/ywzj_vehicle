package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.custom.weapon.data.VehicleThrowerWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.List;

public class VehicleThrower extends AbstractVehicleWeapon<VehicleThrowerWeaponData> {

    private final EntityType<?> entityType;

    public VehicleThrower(AbstractVehicle vehicle, WeaponUnit unit, int index, VehicleThrowerWeaponData data, String serializeId) {
        super(vehicle, unit, index, data, serializeId);
        this.entityType = data.getEntityId() != null && BuiltInRegistries.ENTITY_TYPE.containsKey(data.getEntityId())
                ? BuiltInRegistries.ENTITY_TYPE.getValue(data.getEntityId()) : null;
        if (entityType == null) {
            YwzjVehicle.LOGGER.warn("Unknown thrower entity {} for weapon {}", data.getEntityId(), data.getWeaponId());
        }
    }

    @Override
    protected void reloadFromInventory(int maxCapacity) {
        for (int slot = 0; slot < vehicle.getContainerSize(); slot++) {
            if (!isAmmoForWeapon(vehicle.getItem(slot))) {
                continue;
            }
            ItemStack supply = vehicle.removeItem(slot, 1);
            if (supply.isEmpty()) {
                continue;
            }
            remainAmmo = maxCapacity;
            var remainderTemplate = supply.getCraftingRemainder();
            if (remainderTemplate != null) {
                ItemStack remainder = remainderTemplate.create();
                insertRemainder(slot, remainder);
                for (int target = 0; target < vehicle.getContainerSize() && !remainder.isEmpty(); target++) {
                    insertRemainder(target, remainder);
                }
                if (!remainder.isEmpty()) {
                    vehicle.spawnAtLocation((ServerLevel) vehicle.level(), remainder);
                }
            }
            vehicle.setChanged();
            return;
        }
    }

    private void insertRemainder(int slot, ItemStack remainder) {
        if (remainder.isEmpty() || !vehicle.canPlaceItem(slot, remainder)) {
            return;
        }
        ItemStack stored = vehicle.getItem(slot);
        if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, remainder)) {
            return;
        }
        int limit = Math.min(vehicle.getMaxStackSize(), remainder.getMaxStackSize());
        int count = Math.min(remainder.getCount(), limit - stored.getCount());
        if (count <= 0) {
            return;
        }
        if (stored.isEmpty()) {
            vehicle.setItem(slot, remainder.copyWithCount(count));
        } else {
            stored.grow(count);
        }
        remainder.shrink(count);
    }

    @Override
    public boolean shoot(List<AimContext> aimContexts, LivingEntity shooter) {
        if (entityType == null || vehicle.level().isClientSide() || aimContexts.isEmpty() || isCoolingDown() || isReloading() || !hasAmmo()) {
            return false;
        }
        int shots = Math.min(remainAmmo, aimContexts.size());
        boolean fired = false;
        for (int i = 0; i < shots; i++) {
            AimContext aim = aimContexts.get(i);
            Entity entity = entityType.create(vehicle.level(), EntitySpawnReason.TRIGGERED);
            if (entity == null) {
                continue;
            }
            if (entity instanceof AmmoEntity ammo) {
                ammo.setWeaponId(getData().getWeaponId());
                ammo.vehicle = vehicle;
                ammo.name = getDisplayName();
                ammo.life = getData().getLife();
                ammo.damage = getData().getDamage();
                ammo.headShot = getData().getHeadshotMultiplier();
            }
            if (entity instanceof Projectile projectile) {
                projectile.setOwner(shooter);
            }
            double spread = 0.0172275 * getData().getInaccuracy();
            Vec3 direction = VectorUtil.rotToVec(aim.direction.x, aim.direction.y).add(
                    vehicle.level().getRandom().triangle(0, spread),
                    vehicle.level().getRandom().triangle(0, spread),
                    vehicle.level().getRandom().triangle(0, spread)).normalize();
            entity.snapTo(aim.from.x, aim.from.y, aim.from.z, aim.direction.y, aim.direction.x);
            entity.setDeltaMovement(direction.scale(getData().getVelocity()).add(vehicle.getDeltaMovement()));
            if (vehicle.level().addFreshEntity(entity)) {
                remainAmmo--;
                fired = true;
                vehicle.physicsEngine.recoil(getWeaponUnit(), getData().getRecoil());
            }
        }
        if (fired) {
            lastShootTime = System.currentTimeMillis();
        }
        return fired;
    }

    @Override
    public void onClientFire() {
        playFireSounds();
        List<AimContext> aimContexts = getFiringAimContexts();
        if (aimContexts.isEmpty()) {
            return;
        }
        weaponUnit.countFire(aimContexts.size());
        var particleType = getData().getMuzzleParticle() == null ? null
                : BuiltInRegistries.PARTICLE_TYPE.getValue(getData().getMuzzleParticle());
        if (particleType instanceof SimpleParticleType muzzleParticle) {
            spawnMuzzleParticles(aimContexts, muzzleParticle);
        }
    }

    private void spawnMuzzleParticles(List<AimContext> aimContexts, SimpleParticleType muzzleParticle) {
        for (AimContext aim : aimContexts) {
            Vec3 muzzle = aim.from;
            Vec3 motion = VectorUtil.rotToVec(aim.direction.x, aim.direction.y).scale(getData().getVelocity() * 0.35);
            for (int i = 0; i < 8; i++) {
                vehicle.level().addParticle(muzzleParticle,
                        muzzle.x, muzzle.y, muzzle.z,
                        motion.x + (vehicle.level().getRandom().nextDouble() - 0.5) * 0.08, motion.y,
                        motion.z + (vehicle.level().getRandom().nextDouble() - 0.5) * 0.08);
            }
        }
    }

}

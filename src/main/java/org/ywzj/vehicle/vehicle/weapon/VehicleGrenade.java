package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.world.entity.LivingEntity;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.custom.weapon.data.VehicleGrenadeWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.ActiveProtectionGrenadeEntity;
import org.ywzj.vehicle.entity.weapon.FragGrenadeEntity;
import org.ywzj.vehicle.entity.weapon.GrenadeEntity;
import org.ywzj.vehicle.entity.weapon.SmokeGrenadeEntity;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.List;

public class VehicleGrenade extends AbstractVehicleWeapon<VehicleGrenadeWeaponData> {

    public VehicleGrenade(AbstractVehicle vehicle, WeaponUnit unit, int index, VehicleGrenadeWeaponData data, String serializeId) {
        super(vehicle, unit, index, data, serializeId);
    }

    @Override
    public boolean shoot(List<AimContext> aimContexts, LivingEntity shooter) {
        if (!check(aimContexts, shooter)) {
            return false;
        }
        if (isCoolingDown() || isReloading() || !consumeAmmo(aimContexts)) {
            return false;
        }
        this.lastShootTime = System.currentTimeMillis();

        var vehicle = getVehicle();
        var data = this.getData();

        boolean fired = false;
        for (int i = 0; i < aimContexts.size(); i++) {
            AimContext aimContext = aimContexts.get(i);
            GrenadeEntity entity = switch (data.getGrenade()) {
                case "smoke" -> new SmokeGrenadeEntity(AllEntities.SMOKE_GRENADE.get(), vehicle.level(), data);
                case "frag" -> new FragGrenadeEntity(AllEntities.FRAG_GRENADE.get(), vehicle.level(), data);
                case "aps" -> new ActiveProtectionGrenadeEntity(AllEntities.APS_GRENADE.get(), vehicle.level(), data);
                default -> null;
            };
            if (entity == null) {
                continue;
            }
            entity.shoot(vehicle, getDisplayName(), aimContext.from, aimContext.direction.x, aimContext.direction.y,
                    data.getVelocity(), data.getInaccuracy(), weaponUnit.getOwner());
            fired |= launch(entity, aimContext, i);
        }
        return fired;
    }

}

package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.world.entity.LivingEntity;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.custom.weapon.data.BaseVehicleWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.DecoyFlareEntity;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.List;

public class VehicleDecoyFlare extends AbstractVehicleWeapon<BaseVehicleWeaponData> {

    public VehicleDecoyFlare(AbstractVehicle vehicle, WeaponUnit unit, int index, BaseVehicleWeaponData data, String serializeId) {
        super(vehicle, unit, index, data, serializeId);
    }

    @Override
    public boolean shoot(List<AimContext> aimContexts, LivingEntity shooter) {
        if (isCoolingDown() || isReloading() || !consumeAmmo(aimContexts)) {
            return false;
        }
        this.lastShootTime = System.currentTimeMillis();

        var vehicle = getVehicle();
        var data = this.getData();

        boolean fired = false;
        for (int i = 0; i < aimContexts.size(); i++) {
            AimContext aimContext = aimContexts.get(i);
            DecoyFlareEntity decoyFlareEntity = new DecoyFlareEntity(AllEntities.DECOY_FLARE.get(), vehicle.level(), data.getWeaponId());
            decoyFlareEntity.shoot(vehicle, getDisplayName(), aimContext.from, aimContext.direction.x, aimContext.direction.y, this.getWeaponUnit().getOwner());
            decoyFlareEntity.setDeltaMovement(decoyFlareEntity.getLookAngle().scale(data.getVelocity()).add(vehicle.getDeltaMovement()));
            fired |= launch(decoyFlareEntity, aimContext, i);
        }
        return fired;
    }

}

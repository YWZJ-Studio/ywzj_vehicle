package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.world.entity.LivingEntity;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.custom.weapon.data.VehicleCannonWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.BulletEntity;
import org.ywzj.vehicle.util.CcipUtil;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.List;

public class VehicleCannon extends AbstractVehicleWeapon<VehicleCannonWeaponData> {

    public VehicleCannon(AbstractVehicle vehicle, WeaponUnit unit, int index, VehicleCannonWeaponData data, String serializeId) {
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
            BulletEntity bulletEntity = new BulletEntity(AllEntities.BULLET.get(), vehicle.level(), data);
            bulletEntity.shoot(vehicle, this.getDisplayName(), aimContext.from, aimContext.direction.x, aimContext.direction.y,
                   data.getVelocity(), data.getInaccuracy(), this.getWeaponUnit().getOwner());
            fired |= launch(bulletEntity, aimContext, i);
        }
        return fired;
    }

    @Override
    public double getZeroingAngle(double distance) {
        var data = getData();
        if (distance <= 0 || !Double.isFinite(distance) || data.getVelocity() <= 0) {
            return 0;
        }
        double vx = data.getVelocity();
        double vy = 0;
        double x = 0;
        double drop = 0;
        double damping = 1 - data.getFriction();
        int maxTicks = CcipUtil.predictionTicks(data.getLife());
        for (int tick = 0; tick < maxTicks && vx > 0; tick++) {
            double dx = Math.min(vx, distance - x);
            drop += vy * (dx / vx);
            x += dx;
            if (x >= distance) {
                break;
            }
            vx *= damping;
            vy = vy * damping + PhysicsEngine.G;
        }
        return Math.toDegrees(Math.atan2(drop, x));
    }

}

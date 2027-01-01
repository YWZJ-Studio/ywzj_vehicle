package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.world.entity.LivingEntity;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.custom.weapon.data.VehicleRocketWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.RocketEntity;
import org.ywzj.vehicle.util.CcipUtil;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.List;

public class VehicleRocket extends AbstractVehicleWeapon<VehicleRocketWeaponData> {

    public VehicleRocket(AbstractVehicle vehicle, WeaponUnit unit, int index, VehicleRocketWeaponData data, String serializeId) {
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
            RocketEntity rocketEntity = new RocketEntity(AllEntities.ROCKET.get(), vehicle.level(), data);
            rocketEntity.shoot(vehicle, this.getDisplayName(),
                    aimContext.from, aimContext.direction.x, aimContext.direction.y,
                    data.getInaccuracy(), this.getWeaponUnit().getOwner());
            rocketEntity.setDeltaMovement(rocketEntity.getLookAngle().scale(data.getVelocity()).add(vehicle.getDeltaMovement()));
            fired |= launch(rocketEntity, aimContext, i);
        }
        return fired;
    }

    @Override
    public double getZeroingAngle(double distance) {
        var data = getData();
        if (distance <= 0 || !Double.isFinite(distance) || data.getMass() <= 0) {
            return 0;
        }
        double vx = data.getVelocity();
        double vy = 0;
        double x = 0;
        double drop = 0;
        double acceleration = PhysicsHelper.accelerationPerTick(data.getThrust(), data.getMass());
        int maxTicks = CcipUtil.predictionTicks(data.getLife());
        for (int tick = 1; tick <= maxTicks; tick++) {
            if (tick <= data.getMotorBurnTime()) {
                vx += acceleration;
            }
            double speedSqr = vx * vx + vy * vy;
            if (speedSqr <= 0 || !Double.isFinite(speedSqr)) {
                break;
            }
            double drag = PhysicsHelper.dragAccelerationPerTick(data.getDragCoefficient(), data.getMass(), speedSqr);
            double damping = 1 - drag / Math.sqrt(speedSqr);
            vx *= damping;
            vy = vy * damping + PhysicsEngine.G;
            if (vx <= 0 || !Double.isFinite(vx)) {
                break;
            }
            double dx = Math.min(vx, distance - x);
            drop += vy * (dx / vx);
            x += dx;
            if (x >= distance) {
                break;
            }
        }
        return Math.toDegrees(Math.atan2(drop, x));
    }

}

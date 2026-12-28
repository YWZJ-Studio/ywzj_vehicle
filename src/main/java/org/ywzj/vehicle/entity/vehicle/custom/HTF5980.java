package org.ywzj.vehicle.entity.vehicle.custom;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.vehicle.WheeledVehicle;
import org.ywzj.vehicle.vehicle.part.WeaponBayUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;

public class HTF5980 extends WheeledVehicle {

    private WeaponBayUnit pipe;

    public HTF5980(EntityType<? extends AbstractVehicle> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    @Override
    public void initData() {
        super.initData();
        if (partUnitMap.get("pipe") instanceof WeaponBayUnit pipe) {
            this.pipe = pipe;
        }
        // 发射筒的俯仰由弹舱动画控制
        if (partUnitMap.get("missile") instanceof WeaponUnit missile) {
            missile.rotByAim = false;
        }
    }

    @Override
    public Vec3 tickMove() {
        if (!pipe.isFullyOff()) {
            getDriverControlUnit().reset();
        }
        return super.tickMove();
    }

    @Override
    protected void tickEngineSpeed() {
        if (!pipe.isFullyOff()) {
            getDriverControlUnit().reset();
        }
        super.tickEngineSpeed();
    }

}

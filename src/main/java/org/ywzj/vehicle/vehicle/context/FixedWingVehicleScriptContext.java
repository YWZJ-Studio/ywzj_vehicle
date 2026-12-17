package org.ywzj.vehicle.vehicle.context;

import net.minecraft.util.Mth;
import org.ywzj.vehicle.entity.vehicle.FixedWingVehicle;

public class FixedWingVehicleScriptContext extends VehicleScriptContext<FixedWingVehicle> {

    public FixedWingVehicleScriptContext(FixedWingVehicle entity) {
        super(entity);
    }

    public float getThrottleLevel() {
        return Mth.lerp(getPartialTick(), entity.throttleLevelO, entity.throttleLevel);
    }

    public float getPitchInput() {
        return Mth.lerp(getPartialTick(), entity.pitchInputO, entity.pitchInput);
    }

    public float getYawInput() {
        return Mth.lerp(getPartialTick(), entity.yawInputO, entity.yawInput);
    }

    public float getRollInput() {
        return Mth.lerp(getPartialTick(), entity.rollInputO, entity.rollInput);
    }

}

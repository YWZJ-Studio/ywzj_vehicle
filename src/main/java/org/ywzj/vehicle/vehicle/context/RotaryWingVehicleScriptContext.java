package org.ywzj.vehicle.vehicle.context;

import net.minecraft.util.Mth;
import org.ywzj.vehicle.entity.vehicle.RotaryWingVehicle;

public class RotaryWingVehicleScriptContext extends VehicleScriptContext<RotaryWingVehicle> {

    public RotaryWingVehicleScriptContext(RotaryWingVehicle entity) {
        super(entity);
    }

    public float getCollectivePitch() {
        return Mth.lerp(getPartialTick(), entity.collectivePitchO, entity.collectivePitch);
    }

    public float getPitchInput() {
        return Mth.lerp(getPartialTick(), entity.pitchInputO, entity.pitchInput);
    }

    public float getRollInput() {
        return Mth.lerp(getPartialTick(), entity.rollInputO, entity.rollInput);
    }

    public float getCargoRopeLength() {
        var cargoRope = entity.cargoRope;
        return cargoRope == null ? 0 : cargoRope.getLength();
    }

}

package org.ywzj.vehicle.vehicle.context;

import net.minecraft.util.Mth;
import org.ywzj.vehicle.entity.vehicle.VesselVehicle;

public class VesselVehicleScriptContext extends VehicleScriptContext<VesselVehicle> {

    public VesselVehicleScriptContext(VesselVehicle entity) {
        super(entity);
    }

    public float getForwardSpeed() {
        return entity.getForwardSpeed();
    }

    public float getTurnAngle() {
        return Mth.lerp(getPartialTick(), entity.turnAngleO, entity.turnAngle);
    }

}

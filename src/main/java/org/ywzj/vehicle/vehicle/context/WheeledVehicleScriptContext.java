package org.ywzj.vehicle.vehicle.context;

import net.minecraft.util.Mth;
import org.ywzj.vehicle.entity.vehicle.WheeledVehicle;

public class WheeledVehicleScriptContext extends VehicleScriptContext<WheeledVehicle> {

    public WheeledVehicleScriptContext(WheeledVehicle entity) {
        super(entity);
    }

    public float getForwardSpeed() {
        return entity.getForwardSpeed();
    }

    public float getTurnAngle() {
        return Mth.lerp(getPartialTick(), entity.turnAngleO, entity.turnAngle);
    }

}

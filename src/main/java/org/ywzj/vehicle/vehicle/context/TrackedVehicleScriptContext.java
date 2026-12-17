package org.ywzj.vehicle.vehicle.context;

import org.ywzj.vehicle.entity.vehicle.TrackedVehicle;

public class TrackedVehicleScriptContext extends VehicleScriptContext<TrackedVehicle> {

    public TrackedVehicleScriptContext(TrackedVehicle entity) {
        super(entity);
    }

    public float getForwardSpeed() {
        return entity.getForwardSpeed();
    }

    public float getTurnSpeed() {
        return entity.getTurnSpeed();
    }

}

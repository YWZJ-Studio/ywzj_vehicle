package org.ywzj.vehicle.vehicle.context;

import org.ywzj.vehicle.entity.vehicle.TrackedVehicle;

public class TrackedVehicleContext extends VehicleContext<TrackedVehicle> {

    public TrackedVehicleContext(TrackedVehicle entity) {
        super(entity);
    }

    public float getForwardSpeed() {
        return entity.getForwardSpeed();
    }

    public float getTurnSpeed() {
        return entity.getTurnSpeed();
    }

}

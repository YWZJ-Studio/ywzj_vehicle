package org.ywzj.vehicle.client.render.animation.context;

import org.ywzj.vehicle.entity.vehicle.RotaryWingVehicle;
import org.ywzj.vehicle.vehicle.context.RotaryWingVehicleScriptContext;

public class RotaryWingVehicleContext extends VehicleContext<RotaryWingVehicle, RotaryWingVehicleScriptContext> {

    public RotaryWingVehicleContext(RotaryWingVehicle vehicle) {
        super(vehicle, vehicle.createScriptContext());
    }

}

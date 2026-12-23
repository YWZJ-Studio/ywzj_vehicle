package org.ywzj.vehicle.client.render.animation.context;

import org.ywzj.vehicle.entity.vehicle.RotaryWingVehicle;
import org.ywzj.vehicle.vehicle.context.RotaryWingVehicleContext;

public class ClientRotaryWingVehicleContext extends ClientVehicleContext<RotaryWingVehicle, RotaryWingVehicleContext> {

    public ClientRotaryWingVehicleContext(RotaryWingVehicle vehicle) {
        super(vehicle, vehicle.createScriptContext());
    }

}

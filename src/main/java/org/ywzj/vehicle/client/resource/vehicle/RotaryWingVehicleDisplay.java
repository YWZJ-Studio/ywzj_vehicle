package org.ywzj.vehicle.client.resource.vehicle;

import org.ywzj.vehicle.client.render.animation.context.ClientRotaryWingVehicleContext;
import org.ywzj.vehicle.entity.vehicle.RotaryWingVehicle;

public class RotaryWingVehicleDisplay extends VehicleDisplay<RotaryWingVehicle, ClientRotaryWingVehicleContext> {

    public RotaryWingVehicleDisplay(VehicleDisplayPojo pojo) {
        super(pojo);
    }

    @Override
    protected ClientRotaryWingVehicleContext createContext(RotaryWingVehicle entity) {
        return new ClientRotaryWingVehicleContext(entity);
    }

}

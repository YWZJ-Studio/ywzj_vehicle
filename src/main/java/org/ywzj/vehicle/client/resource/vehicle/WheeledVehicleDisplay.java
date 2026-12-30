package org.ywzj.vehicle.client.resource.vehicle;

import org.ywzj.vehicle.client.render.animation.context.ClientWheeledVehicleContext;
import org.ywzj.vehicle.entity.vehicle.WheeledVehicle;

public class WheeledVehicleDisplay extends VehicleDisplay<WheeledVehicle, ClientWheeledVehicleContext> {

    public WheeledVehicleDisplay(VehicleDisplayPojo pojo) {
        super(pojo);
    }

    @Override
    protected ClientWheeledVehicleContext createContext(WheeledVehicle entity) {
        return new ClientWheeledVehicleContext(entity);
    }

}

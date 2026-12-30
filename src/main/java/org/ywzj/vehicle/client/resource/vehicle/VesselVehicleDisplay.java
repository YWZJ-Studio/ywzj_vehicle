package org.ywzj.vehicle.client.resource.vehicle;

import org.ywzj.vehicle.client.render.animation.context.ClientVesselVehicleContext;
import org.ywzj.vehicle.entity.vehicle.VesselVehicle;

public class VesselVehicleDisplay extends VehicleDisplay<VesselVehicle, ClientVesselVehicleContext> {

    public VesselVehicleDisplay(VehicleDisplayPojo pojo) {
        super(pojo);
    }

    @Override
    protected ClientVesselVehicleContext createContext(VesselVehicle entity) {
        return new ClientVesselVehicleContext(entity);
    }

}

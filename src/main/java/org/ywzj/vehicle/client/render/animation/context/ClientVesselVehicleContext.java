package org.ywzj.vehicle.client.render.animation.context;

import org.ywzj.vehicle.entity.vehicle.VesselVehicle;
import org.ywzj.vehicle.vehicle.context.VesselVehicleContext;

public class ClientVesselVehicleContext extends ClientVehicleContext<VesselVehicle, VesselVehicleContext> {

    public ClientVesselVehicleContext(VesselVehicle vehicle) {
        super(vehicle, vehicle.createScriptContext());
    }

    @Override
    public float getBindingValue(String source, Float param) {
        return switch (source) {
            case "steering_angle" -> -scriptContext.getTurnAngle() * 16f;
            default -> super.getBindingValue(source, param);
        };
    }

}

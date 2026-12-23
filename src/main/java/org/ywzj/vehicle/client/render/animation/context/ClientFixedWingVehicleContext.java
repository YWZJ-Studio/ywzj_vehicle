package org.ywzj.vehicle.client.render.animation.context;

import org.ywzj.vehicle.entity.vehicle.FixedWingVehicle;
import org.ywzj.vehicle.vehicle.context.FixedWingVehicleContext;
import org.ywzj.vehicle.vehicle.part.AfterburnerUnit;

public class ClientFixedWingVehicleContext extends ClientVehicleContext<FixedWingVehicle, FixedWingVehicleContext> {

    public ClientFixedWingVehicleContext(FixedWingVehicle vehicle) {
        super(vehicle, vehicle.createScriptContext());
    }

    public void setAfterburnerRotation(int afterburnerIndex, float xRot, float yRot) {
        if (afterburnerIndex >= 0 && afterburnerIndex < entity.afterburnerUnits.size()) {
            AfterburnerUnit afterburnerUnit = entity.afterburnerUnits.get(afterburnerIndex);
            afterburnerUnit.setXRot(xRot);
            afterburnerUnit.setYRot(yRot);
        }
    }

}

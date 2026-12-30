package org.ywzj.vehicle.client.resource.vehicle;

import org.ywzj.vehicle.client.render.animation.context.ClientVehicleContext;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

// 拿来规避神秘泛型检查的，白板display
public class SimpleVehicleDisplay extends VehicleDisplay<AbstractVehicle, ClientVehicleContext<AbstractVehicle, ?>> {

    public SimpleVehicleDisplay(VehicleDisplayPojo pojo) {
        super(pojo);
    }

    @Override
    protected ClientVehicleContext<AbstractVehicle, ?> createContext(AbstractVehicle entity) {
        return new ClientVehicleContext<>(entity, entity.createScriptContext());
    }

}

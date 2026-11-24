package org.ywzj.vehicle.api.entity;

import net.minecraft.resources.Identifier;
import org.ywzj.vehicle.YwzjVehicle;

public interface ICustomVehicle {

    String TAG_VEHICLE_ID = "YwzjVehicleId";
    String TAG_VEHICLE_DISPLAY_ID = "YwzjVehicleDisplayId";
    Identifier EMPTY_ID = YwzjVehicle.modLocation("empty");

    Identifier getVehicleId();

    void setVehicleId(Identifier vehicleId);

    Identifier getDisplayId();

    void setDisplayId(Identifier displayId);

}

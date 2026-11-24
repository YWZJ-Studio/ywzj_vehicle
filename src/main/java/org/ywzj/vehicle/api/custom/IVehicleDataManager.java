package org.ywzj.vehicle.api.custom;

import net.minecraft.resources.Identifier;
import org.ywzj.vehicle.custom.vehicle.BaseVehicleData;

import java.util.Map;
import java.util.Optional;

public interface IVehicleDataManager {

    Map<Identifier, BaseVehicleData> getVehicleData();

    Optional<BaseVehicleData> getVehicleData(Identifier id);

}

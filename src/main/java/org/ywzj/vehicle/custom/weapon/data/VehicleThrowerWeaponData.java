package org.ywzj.vehicle.custom.weapon.data;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;

public class VehicleThrowerWeaponData extends BaseVehicleWeaponData {

    @SerializedName("entity_id")
    private Identifier entityId;

    @SerializedName("muzzle_particle")
    private Identifier muzzleParticle;

    public Identifier getEntityId() {
        return entityId;
    }

    public Identifier getMuzzleParticle() {
        return muzzleParticle;
    }

}

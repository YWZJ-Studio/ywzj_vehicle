package org.ywzj.vehicle.custom.part.data;

import com.google.gson.annotations.SerializedName;
import net.minecraft.world.phys.Vec3;

public class DoorUnitPojo extends SwitchableUnitPojo {

    @SerializedName("door_for_seat_id")
    public String doorForSeatId;

    @SerializedName("door_dismount_offset")
    public Vec3 doorDismountOffset;

}

package org.ywzj.vehicle.custom.part.data;

import net.minecraft.world.phys.Vec3;

public class DoorUnitData extends SwitchableUnitData {

    protected String doorForSeatId;
    protected Vec3 doorDismountOffset;

    public DoorUnitData(String id) {
        super(id);
    }

    public DoorUnitData(DoorUnitPojo pojo) {
        super(pojo);
        this.doorForSeatId = pojo.doorForSeatId;
        this.doorDismountOffset = pojo.doorDismountOffset;
    }

    public String getDoorForSeatId() {
        return doorForSeatId;
    }

    public void setDoorForSeatId(String doorForSeatId) {
        this.doorForSeatId = doorForSeatId;
    }

    public Vec3 getDoorDismountOffset() {
        return doorDismountOffset;
    }

}

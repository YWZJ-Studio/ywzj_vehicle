package org.ywzj.vehicle.custom.part.data;

public class HookUnitData extends PartUnitData {

    private final int maxConnections;

    public HookUnitData(HookUnitPojo pojo) {
        super(pojo);
        this.maxConnections = Math.max(1, pojo.maxConnections);
    }

    public int getMaxConnections() {
        return maxConnections;
    }

}

package org.ywzj.vehicle.custom.part.data;

public class LandingGearUnitData extends PartUnitData {

    protected float dragK;
    private int deploymentTicks = 40;

    public LandingGearUnitData(String id) {
        super(id);
    }

    public LandingGearUnitData(LandingGearUnitPojo pojo) {
        super(pojo);
        this.dragK = pojo.dragK;
        this.deploymentTicks = Math.max(1, pojo.deploymentTicks);
    }

    public int getDeploymentTicks() {
        return deploymentTicks;
    }

    public float getDragK() {
        return dragK;
    }

    public void setDragK(float dragK) {
        this.dragK = dragK;
    }

}

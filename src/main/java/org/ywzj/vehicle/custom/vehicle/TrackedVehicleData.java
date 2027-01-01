package org.ywzj.vehicle.custom.vehicle;

import net.minecraft.world.level.Level;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.vehicle.TrackedVehicle;
import org.ywzj.vehicle.vehicle.pojo.TrackHandlingInfo;

public class TrackedVehicleData extends BaseVehicleData<TrackedVehicle> {

    public float brakeForce;
    public float forwardForce;
    public float backwardForce;
    public float maxSpeedForward;
    public float maxSpeedBackward;
    public boolean dualFlow;
    public float turnAcceleration;
    public float maxTurn;
    public float trackSize;
    public TrackHandlingInfo handling;

    @Override
    public AbstractVehicle fromCustom(Level level) {
        return new TrackedVehicle(AllEntities.TRACKED_VEHICLE.get(), level);
    }

    public void build(TrackedVehicleDataPojo pojo) {
        super.build(pojo);
        this.brakeForce = pojo.attributes.brakeForce != null ? pojo.attributes.brakeForce : physicsInfo.mass * 8;
        this.forwardForce = pojo.attributes.forwardForce != null ? pojo.attributes.forwardForce : physicsInfo.mass * 6;
        this.backwardForce = pojo.attributes.backwardForce != null ? pojo.attributes.backwardForce : physicsInfo.mass * 6;
        this.maxSpeedForward = pojo.attributes.maxSpeedForward;
        this.maxSpeedBackward = pojo.attributes.maxSpeedBackward;
        this.dualFlow = pojo.attributes.dualFlow;
        this.turnAcceleration = pojo.attributes.turnAcceleration;
        this.maxTurn = pojo.attributes.maxTurn;
        this.trackSize = pojo.attributes.trackSize;
        this.handling = pojo.attributes.handling;
        this.handling.validate();
    }

    public void inject(TrackedVehicle vehicle) {
        vehicle.brakeForce = this.brakeForce;
        vehicle.forwardForce = this.forwardForce;
        vehicle.backwardForce = this.backwardForce;
        vehicle.maxSpeedForward = this.maxSpeedForward;
        vehicle.maxSpeedBackward = this.maxSpeedBackward;
        vehicle.dualFlow = this.dualFlow;
        vehicle.turnAcceleration = this.turnAcceleration;
        vehicle.maxTurn = this.maxTurn;
        vehicle.trackSize = this.trackSize;
        vehicle.handling = this.handling;
        if (!dualFlow) {
            vehicle.initTrackPivots();
        }
    }

}

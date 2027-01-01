package org.ywzj.vehicle.custom.vehicle;

import com.google.gson.annotations.SerializedName;
import org.ywzj.vehicle.vehicle.pojo.TrackHandlingInfo;

public class TrackedVehicleDataPojo extends BaseVehicleDataPojo {

    @SerializedName("attributes")
    public TrackedVehicleAttributes attributes;

    public static class TrackedVehicleAttributes {

        @SerializedName("brake_force")
        public Float brakeForce;

        @SerializedName("forward_force")
        public Float forwardForce;

        @SerializedName("backward_force")
        public Float backwardForce;

        @SerializedName("max_speed_forward")
        public float maxSpeedForward;

        @SerializedName("max_speed_backward")
        public float maxSpeedBackward;

        @SerializedName("dual_flow")
        public boolean dualFlow = true;

        @SerializedName("turn_acceleration")
        public float turnAcceleration;

        @SerializedName("max_turn")
        public float maxTurn;

        @SerializedName("track_size")
        public float trackSize = 0.3f;

        @SerializedName("handling")
        public TrackHandlingInfo handling = new TrackHandlingInfo();

    }

}

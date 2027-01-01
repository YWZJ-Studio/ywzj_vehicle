package org.ywzj.vehicle.vehicle.pojo;

import com.google.gson.annotations.SerializedName;
import net.minecraft.util.Mth;

public class WheelHandlingInfo {

    @SerializedName("front_peak")
    public float frontPeak = 12.8f;

    @SerializedName("rear_peak")
    public float rearPeak = 14.8f;

    @SerializedName("rear_drive_share")
    public float rearDriveShare = 0.7f;

    @SerializedName("high_speed_steer")
    public float highSpeedSteer = 0.5f;

    @SerializedName("handbrake_grip")
    public float handbrakeGrip = 0.3f;

    @SerializedName("recovery")
    public float recovery = 0.6f;

    @SerializedName("stability")
    public float stability = 0.8f;

    @SerializedName("yaw_damping")
    public float yawDamping = 0.5f;

    @SerializedName("corner_drive_limit")
    public float cornerDriveLimit = 0.5f;

    public void validate() {
        WheelHandlingInfo defaults = new WheelHandlingInfo();
        frontPeak = limit(frontPeak, defaults.frontPeak, 100);
        rearPeak = limit(rearPeak, defaults.rearPeak, 100);
        rearDriveShare = limit(rearDriveShare, defaults.rearDriveShare, 1);
        highSpeedSteer = limit(highSpeedSteer, defaults.highSpeedSteer, 1);
        handbrakeGrip = limit(handbrakeGrip, defaults.handbrakeGrip, 1);
        recovery = limit(recovery, defaults.recovery, 60);
        stability = limit(stability, defaults.stability, 1);
        yawDamping = limit(yawDamping, defaults.yawDamping, 20);
        cornerDriveLimit = limit(cornerDriveLimit, defaults.cornerDriveLimit, 1);
    }

    static float limit(float value, float fallback, float max) {
        return Float.isFinite(value) ? Mth.clamp(value, 0, max) : fallback;
    }

}

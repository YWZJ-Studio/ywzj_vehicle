package org.ywzj.vehicle.vehicle.pojo;

import com.google.gson.annotations.SerializedName;

public class TrackHandlingInfo {

    @SerializedName("peak")
    public float peak = 12.5f;

    @SerializedName("slide_grip")
    public float slideGrip = 0.8f;

    public void validate() {
        TrackHandlingInfo defaults = new TrackHandlingInfo();
        peak = WheelHandlingInfo.limit(peak, defaults.peak, 100);
        slideGrip = WheelHandlingInfo.limit(slideGrip, defaults.slideGrip, 1);
    }

}

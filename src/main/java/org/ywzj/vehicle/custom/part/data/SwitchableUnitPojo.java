package org.ywzj.vehicle.custom.part.data;

import com.google.gson.annotations.SerializedName;

public class SwitchableUnitPojo extends PartUnitPojo {

    @SerializedName("switch_animation")
    public String switchAnimation;

    @SerializedName("open_sound")
    public String openSound;

    @SerializedName("close_sound")
    public String closeSound;

}

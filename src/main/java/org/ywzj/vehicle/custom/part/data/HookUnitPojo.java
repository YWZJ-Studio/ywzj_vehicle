package org.ywzj.vehicle.custom.part.data;

import com.google.gson.annotations.SerializedName;

public class HookUnitPojo extends PartUnitPojo {

    @SerializedName("max_connections")
    public int maxConnections = 4;

    public HookUnitPojo() {
        this.isSeat = false;
    }

}

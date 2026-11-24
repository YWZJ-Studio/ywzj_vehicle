package org.ywzj.vehicle.client.shader;

public class OverloadHandler {

    private static boolean active;

    public static void setActive(boolean active) {
        OverloadHandler.active = active;
    }

    public static boolean isActive() {
        return active;
    }

}

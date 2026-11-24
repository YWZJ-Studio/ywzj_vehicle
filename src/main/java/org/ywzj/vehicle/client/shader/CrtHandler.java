package org.ywzj.vehicle.client.shader;

public class CrtHandler {

    private static boolean active;

    public static void setActive(boolean active) {
        CrtHandler.active = active;
    }

    public static boolean isActive() {
        return active;
    }

}

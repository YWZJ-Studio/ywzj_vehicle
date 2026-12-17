package org.ywzj.vehicle.api.event;

import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Event;
import org.ywzj.vehicle.api.client.light.DynamicLight;

import java.util.function.Consumer;

public final class GatherDynamicLightsEvent extends Event {

    private final Vec3 camera;
    private final float partialTick;
    private final Consumer<DynamicLight> collector;

    public GatherDynamicLightsEvent(Vec3 camera, float partialTick, Consumer<DynamicLight> collector) {
        this.camera = camera;
        this.partialTick = partialTick;
        this.collector = collector;
    }

    public Vec3 getCameraPosition() {
        return camera;
    }

    public float getPartialTick() {
        return partialTick;
    }

    public void add(DynamicLight light) {
        collector.accept(light);
    }

}

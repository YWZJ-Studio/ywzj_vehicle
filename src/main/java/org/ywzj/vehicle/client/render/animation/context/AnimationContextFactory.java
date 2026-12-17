package org.ywzj.vehicle.client.render.animation.context;

import net.minecraft.world.entity.Entity;
import org.ywzj.vehicle.entity.vehicle.*;
import org.ywzj.vehicle.vehicle.context.BaseScriptContext;

/**
 * Factory for creating animation contexts for specific entity types.
 * This allows VehicleDisplay to create the correct context type at runtime.
 *
 * @param <E> Entity type
 * @param <CTX> Context type
 */
@FunctionalInterface
public interface AnimationContextFactory<E extends Entity, CTX extends EntityContext<E, ?>> {
    
    /**
     * Create a new animation context for the given entity
     */
    CTX create(E entity);
    
    /**
     * Factory for vehicle contexts
     */
    static <E extends AbstractVehicle> AnimationContextFactory<E, VehicleContext<E, ?>> vehicle() {
        return vehicle -> new VehicleContext<>(vehicle, vehicle.createScriptContext());
    }

    static AnimationContextFactory<WheeledVehicle, WheeledVehicleContext> wheeledVehicle() {
        return WheeledVehicleContext::new;
    }

    static AnimationContextFactory<TrackedVehicle, TrackedVehicleContext> trackedVehicle() {
        return TrackedVehicleContext::new;
    }

    static AnimationContextFactory<VesselVehicle, VesselVehicleContext> vesselVehicle() {
        return VesselVehicleContext::new;
    }

    static AnimationContextFactory<RotaryWingVehicle, RotaryWingVehicleContext> rotaryWingVehicle() {
        return RotaryWingVehicleContext::new;
    }

    static AnimationContextFactory<FixedWingVehicle, FixedWingVehicleContext> fixedWingVehicle() {
        return FixedWingVehicleContext::new;
    }

    /**
     * Factory for generic entity contexts
     */
    static <E extends Entity> AnimationContextFactory<E, EntityContext<E, BaseScriptContext>> entity() {
        return entity -> new EntityContext<>(entity, new BaseScriptContext());
    }
}

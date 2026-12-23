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
    static <E extends AbstractVehicle> AnimationContextFactory<E, ClientVehicleContext<E, ?>> vehicle() {
        return vehicle -> new ClientVehicleContext<>(vehicle, vehicle.createScriptContext());
    }

    static AnimationContextFactory<WheeledVehicle, ClientWheeledVehicleContext> wheeledVehicle() {
        return ClientWheeledVehicleContext::new;
    }

    static AnimationContextFactory<TrackedVehicle, ClientTrackedVehicleContext> trackedVehicle() {
        return ClientTrackedVehicleContext::new;
    }

    static AnimationContextFactory<VesselVehicle, ClientVesselVehicleContext> vesselVehicle() {
        return ClientVesselVehicleContext::new;
    }

    static AnimationContextFactory<RotaryWingVehicle, ClientRotaryWingVehicleContext> rotaryWingVehicle() {
        return ClientRotaryWingVehicleContext::new;
    }

    static AnimationContextFactory<FixedWingVehicle, ClientFixedWingVehicleContext> fixedWingVehicle() {
        return ClientFixedWingVehicleContext::new;
    }

    /**
     * Factory for generic entity contexts
     */
    static <E extends Entity> AnimationContextFactory<E, EntityContext<E, BaseScriptContext>> entity() {
        return entity -> new EntityContext<>(entity, new BaseScriptContext());
    }
}

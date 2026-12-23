package org.ywzj.vehicle.vehicle;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

@Mod.EventBusSubscriber
public class VehicleManager {

    private static final Map<Level, Set<AbstractVehicle>> VEHICLES = new ConcurrentHashMap<>();

    public static void add(AbstractVehicle vehicle) {
        VEHICLES.computeIfAbsent(vehicle.level(), level -> new LinkedHashSet<>()).add(vehicle);
    }

    public static void remove(AbstractVehicle vehicle) {
        Set<AbstractVehicle> vehicles = VEHICLES.get(vehicle.level());
        if (vehicles != null) {
            vehicles.remove(vehicle);
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        VEHICLES.remove(event.getLevel());
    }

    public static List<Entity> getEntities(Entity source, AABB box, Predicate<Entity> filter) {
        Level level = source.level();
        return addVehicles(level, source, box, filter, level.getEntities(source, box, filter));
    }

    public static List<Entity> addVehicles(Level level, Entity source, AABB box, Predicate<Entity> filter, List<Entity> entities) {
        for (AbstractVehicle vehicle : VEHICLES.getOrDefault(level, Set.of())) {
            if (vehicle != source && !vehicle.isRemoved() && vehicle.getBoundingBox().intersects(box)
                    && !entities.contains(vehicle) && filter.test(vehicle)) {
                entities.add(vehicle);
            }
        }
        return entities;
    }

}

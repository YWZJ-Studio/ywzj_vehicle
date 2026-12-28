package org.ywzj.vehicle.vehicle;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;

import java.util.*;
import java.util.function.Predicate;

@Mod.EventBusSubscriber
public class AmmoManager {

    private static final Map<ServerLevel, Set<AmmoEntity>> AMMO = new HashMap<>();

    public static void add(ServerLevel level, AmmoEntity ammo) {
        AMMO.computeIfAbsent(level, key -> new LinkedHashSet<>()).add(ammo);
    }

    public static void remove(ServerLevel level, AmmoEntity ammo) {
        Set<AmmoEntity> entities = AMMO.get(level);
        if (entities != null) {
            entities.remove(ammo);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        Set<AmmoEntity> entities = AMMO.get(level);
        if (entities == null || entities.isEmpty()) {
            return;
        }
        int tick = level.getServer().getTickCount();
        // 命中或拦截可能在更新中移除其他弹药
        for (AmmoEntity ammo : entities.toArray(AmmoEntity[]::new)) {
            if (ammo.lastServerTick != tick && !ammo.isRemoved() && ammo.isAddedToWorld()
                    && !ammo.isPassenger() && ammo.canUpdate()) {
                level.guardEntityTick(level::tickNonPassenger, ammo);
            }
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            AMMO.remove(level);
        }
    }

    public static List<Entity> getEntities(Entity source, AABB box, Predicate<Entity> filter) {
        List<Entity> entities = source.level().getEntities(source, box, filter);
        if (source.level() instanceof ServerLevel level) {
            for (AmmoEntity ammo : AMMO.getOrDefault(level, Set.of())) {
                if (ammo != source && !ammo.isRemoved() && ammo.getBoundingBox().intersects(box)
                        && !entities.contains(ammo) && filter.test(ammo)) {
                    entities.add(ammo);
                }
            }
        }
        return entities;
    }

}

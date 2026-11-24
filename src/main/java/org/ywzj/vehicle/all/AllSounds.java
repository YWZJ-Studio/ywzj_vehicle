package org.ywzj.vehicle.all;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ywzj.vehicle.YwzjVehicle;

public class AllSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(Registries.SOUND_EVENT, YwzjVehicle.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_HURT = registerSoundEvent("vehicle_hurt", YwzjVehicle.modLocation("vehicle_hurt"));
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_HIT_SMALL = registerSoundEvent("vehicle_hit_small", YwzjVehicle.modLocation("vehicle_hit_small"));
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_HIT_MED = registerSoundEvent("vehicle_hit_med", YwzjVehicle.modLocation("vehicle_hit_med"));
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_HIT_BIG = registerSoundEvent("vehicle_hit_big", YwzjVehicle.modLocation("vehicle_hit_big"));
    public static final DeferredHolder<SoundEvent, SoundEvent> IR_TRACK_ALARM = registerSoundEvent("ir_track_alarm", YwzjVehicle.modLocation("ir_track_alarm"));
    public static final DeferredHolder<SoundEvent, SoundEvent> RADAR_SEARCH_WARN = registerSoundEvent("radar_search_warn", YwzjVehicle.modLocation("radar_search_warn"));
    public static final DeferredHolder<SoundEvent, SoundEvent> RADAR_LOCK_WARN = registerSoundEvent("radar_lock_warn", YwzjVehicle.modLocation("radar_lock_warn"));
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_LAUNCH_WARN = registerSoundEvent("missile_launch_warn", YwzjVehicle.modLocation("missile_launch_warn"));
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_7_62MM_SHOT = registerSoundEvent("gun_7.62mm_shot", YwzjVehicle.modLocation("gun_7.62mm_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_12_7MM_SHOT = registerSoundEvent("gun_12.7mm_shot", YwzjVehicle.modLocation("gun_12.7mm_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_14_5MM_SHOT = registerSoundEvent("gun_14.5mm_shot", YwzjVehicle.modLocation("gun_14.5mm_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> AUTO_CANNON_SHOT = registerSoundEvent("auto_cannon_shot", YwzjVehicle.modLocation("auto_cannon_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> ROTARY_CANNON_SHOT_START = registerSoundEvent("rotary_cannon_shot_start", YwzjVehicle.modLocation("rotary_cannon_shot_start"));
    public static final DeferredHolder<SoundEvent, SoundEvent> ROTARY_CANNON_SHOT = registerSoundEvent("rotary_cannon_shot", YwzjVehicle.modLocation("rotary_cannon_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> LARGE_ROTARY_CANNON_SHOT_START = registerSoundEvent("large_rotary_cannon_shot_start", YwzjVehicle.modLocation("large_rotary_cannon_shot_start"));
    public static final DeferredHolder<SoundEvent, SoundEvent> LARGE_ROTARY_CANNON_SHOT = registerSoundEvent("large_rotary_cannon_shot", YwzjVehicle.modLocation("large_rotary_cannon_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> FLAMETHROWER_SHOT_START = registerSoundEvent("flamethrower_shot_start", YwzjVehicle.modLocation("flamethrower_shot_start"));
    public static final DeferredHolder<SoundEvent, SoundEvent> FLAMETHROWER_SHOT = registerSoundEvent("flamethrower_shot", YwzjVehicle.modLocation("flamethrower_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_125_MM_SHOT = registerSoundEvent("cannon_125mm_shot", YwzjVehicle.modLocation("cannon_125mm_shot"));
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_LAUNCH = registerSoundEvent("rocket_launch", YwzjVehicle.modLocation("rocket_launch"));
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_LAUNCH = registerSoundEvent("missile_launch", YwzjVehicle.modLocation("missile_launch"));
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_FLYING = registerSoundEvent("rocket_flying", YwzjVehicle.modLocation("rocket_flying"));
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_DROP = registerSoundEvent("bomb_drop", YwzjVehicle.modLocation("bomb_drop"));
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_WHISTLE = registerSoundEvent("bomb_whistle", YwzjVehicle.modLocation("bomb_whistle"));
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMBS_INCOMING = registerSoundEvent("bombs_incoming", YwzjVehicle.modLocation("bombs_incoming"));
    public static final DeferredHolder<SoundEvent, SoundEvent> CANNON_SHELL_DROP = registerSoundEvent("cannon_shell_drop", YwzjVehicle.modLocation("cannon_shell_drop"));
    public static final DeferredHolder<SoundEvent, SoundEvent> SMOKE_GRENADE_LAUNCH = registerSoundEvent("smoke_grenade_launch", YwzjVehicle.modLocation("smoke_grenade_launch"));
    public static final DeferredHolder<SoundEvent, SoundEvent> DECOY_FLARE_LAUNCH = registerSoundEvent("decoy_flare_launch", YwzjVehicle.modLocation("decoy_flare_launch"));
    public static final DeferredHolder<SoundEvent, SoundEvent> DECOY_FLARE_TAIL = registerSoundEvent("decoy_flare_tail", YwzjVehicle.modLocation("decoy_flare_tail"));
    public static final DeferredHolder<SoundEvent, SoundEvent> SMOKE_GRENADE_EXPLOSION = registerSoundEvent("smoke_grenade_explosion", YwzjVehicle.modLocation("smoke_grenade_explosion"));
    public static final DeferredHolder<SoundEvent, SoundEvent> TIRE_SQUEAL = registerSoundEvent("tire_squeal", YwzjVehicle.modLocation("tire_squeal"));
    public static final DeferredHolder<SoundEvent, SoundEvent> LANDING = registerSoundEvent("landing", YwzjVehicle.modLocation("landing"));
    public static final DeferredHolder<SoundEvent, SoundEvent> AEROBATICS_SMOKE_START = registerSoundEvent("aerobatics_smoke_start", YwzjVehicle.modLocation("aerobatics_smoke_start"));
    public static final DeferredHolder<SoundEvent, SoundEvent> AEROBATICS_SMOKE_LOOP = registerSoundEvent("aerobatics_smoke_loop", YwzjVehicle.modLocation("aerobatics_smoke_loop"));
    public static final DeferredHolder<SoundEvent, SoundEvent> TURRET_TURN_SERVO_V = registerSoundEvent("turret_turn_servo_v", YwzjVehicle.modLocation("turret_turn_servo_v"));
    public static final DeferredHolder<SoundEvent, SoundEvent> TURRET_TURN_SERVO_H = registerSoundEvent("turret_turn_servo_h", YwzjVehicle.modLocation("turret_turn_servo_h"));
    public static final DeferredHolder<SoundEvent, SoundEvent> SELECT_WEAPON = registerSoundEvent("select_weapon", YwzjVehicle.modLocation("select_weapon"));
    public static final DeferredHolder<SoundEvent, SoundEvent> PARACHUTE_OPEN = registerSoundEvent("parachute_open", YwzjVehicle.modLocation("parachute_open"));
    public static final DeferredHolder<SoundEvent, SoundEvent> PARACHUTE_DOWN = registerSoundEvent("parachute_down", YwzjVehicle.modLocation("parachute_down"));

    public static final DeferredHolder<SoundEvent, SoundEvent> LAV150_ENGINE_START = registerSoundEvent("lav150_engine_start", YwzjVehicle.modLocation("lav150_engine_start"));
    public static final DeferredHolder<SoundEvent, SoundEvent> LAV150_ENGINE_IDLE = registerSoundEvent("lav150_engine_idle", YwzjVehicle.modLocation("lav150_engine_idle"));
    public static final DeferredHolder<SoundEvent, SoundEvent> LAV150_ENGINE_RUN = registerSoundEvent("lav150_engine_run", YwzjVehicle.modLocation("lav150_engine_run"));

    private static DeferredHolder<SoundEvent, SoundEvent> registerSoundEvent(String name, Identifier soundResourceLocation) {
        DeferredHolder<SoundEvent, SoundEvent> soundEventRegistryObject = SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(soundResourceLocation));
        return soundEventRegistryObject;
    }

    public static void register(IEventBus eventBus) {
        SOUND_EVENTS.register(eventBus);
    }

}

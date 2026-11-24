package org.ywzj.vehicle.all;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.ywzj.vehicle.YwzjVehicle;

@EventBusSubscriber(value = Dist.CLIENT)
public class AllKeys {

    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(YwzjVehicle.modLocation("vehicle"));

    // 控制类
    public static final KeyMapping FORWARD = key("forward", InputConstants.Type.KEYBOARD, InputConstants.KEY_W);
    public static final KeyMapping BACKWARD = key("backward", InputConstants.Type.KEYBOARD, InputConstants.KEY_S);
    public static final KeyMapping LEFT = key("left", InputConstants.Type.KEYBOARD, InputConstants.KEY_A);
    public static final KeyMapping RIGHT = key("right", InputConstants.Type.KEYBOARD, InputConstants.KEY_D);
    public static final KeyMapping UP = key("up", InputConstants.Type.KEYBOARD, InputConstants.KEY_SPACE);
    public static final KeyMapping DOWN = key("down", InputConstants.Type.KEYBOARD, InputConstants.KEY_LSHIFT);
    public static final KeyMapping LEFT_YAW = key("left_yaw", InputConstants.Type.KEYBOARD, InputConstants.KEY_Q);
    public static final KeyMapping RIGHT_YAW = key("right_yaw", InputConstants.Type.KEYBOARD, InputConstants.KEY_E);
    public static final KeyMapping FUNCTIONAL_UP = key("functional_up", InputConstants.Type.KEYBOARD, InputConstants.KEY_UP);
    public static final KeyMapping FUNCTIONAL_DOWN = key("functional_down", InputConstants.Type.KEYBOARD, InputConstants.KEY_DOWN);
    public static final KeyMapping FUNCTIONAL_LEFT = key("functional_left", InputConstants.Type.KEYBOARD, InputConstants.KEY_LEFT);
    public static final KeyMapping FUNCTIONAL_RIGHT = key("functional_right", InputConstants.Type.KEYBOARD, InputConstants.KEY_RIGHT);
    public static final KeyMapping TOGGLE_ENGINE = key("toggle_engine", InputConstants.Type.KEYBOARD, InputConstants.KEY_I);
    public static final KeyMapping TOGGLE_LANDING_GEAR = key("toggle_landing_gear", InputConstants.Type.KEYBOARD, InputConstants.KEY_G);
    public static final KeyMapping TOGGLE_AIRBRAKE = key("toggle_airbrake", InputConstants.Type.KEYBOARD, InputConstants.KEY_LCONTROL);
    public static final KeyMapping TOGGLE_HOVER_MODE = key("toggle_hover_mode", InputConstants.Type.KEYBOARD, InputConstants.KEY_Z);
    public static final KeyMapping TOGGLE_RADAR = key("toggle_radar", InputConstants.Type.KEYBOARD, InputConstants.KEY_3);
    public static final KeyMapping TOGGLE_THERMAL_IMAGING = key("toggle_thermal_imaging", InputConstants.Type.KEYBOARD, InputConstants.KEY_4);
    public static final KeyMapping SHIFT_DOWN = key("shift_down", InputConstants.Type.KEYBOARD, InputConstants.KEY_Q);
    public static final KeyMapping SHIFT_UP = key("shift_up", InputConstants.Type.KEYBOARD, InputConstants.KEY_E);

    // 武器控制类
    public static final KeyMapping MAIN_WEAPON_SHOOT = key("main_weapon_shoot", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_LEFT);
    public static final KeyMapping SECONDARY_WEAPON_SHOOT = key("secondary_weapon_shoot", InputConstants.Type.KEYBOARD, InputConstants.KEY_1);
    public static final KeyMapping SECONDARY_WEAPON_SWITCH = key("secondary_weapon_switch", InputConstants.Type.KEYBOARD, InputConstants.KEY_2);
    public static final KeyMapping MULTI_WEAPON_SWITCH = key("multi_weapon_switch", InputConstants.Type.KEYBOARD, InputConstants.KEY_F);
    public static final KeyMapping MAGNIFICATION_CHANGE = key("magnification_change", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_RIGHT);
    public static final KeyMapping FIRE_CONTROL_LOCK = key("fire_control_lock", InputConstants.Type.KEYBOARD, InputConstants.KEY_R);
    public static final KeyMapping PRESET_COORDINATE_INPUT = key("preset_coordinate_input", InputConstants.Type.KEYBOARD, InputConstants.KEY_N);
    public static final KeyMapping DECOY_FLARE_LAUNCH = key("decoy_flare_launch", InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT);
    public static final KeyMapping SMOKE_GRENADE_LAUNCH = key("smoke_grenade_launch", InputConstants.Type.KEYBOARD, InputConstants.KEY_H);
    public static final KeyMapping TOGGLE_SEEKER = key("toggle_seeker", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_MIDDLE);
    public static final KeyMapping TOGGLE_WEAPON_BAY = key("toggle_weapon_bay", InputConstants.Type.KEYBOARD, InputConstants.KEY_U);
    public static final KeyMapping TOGGLE_AEROBATIC_SMOKE = key("toggle_aerobatic_smoke", InputConstants.Type.KEYBOARD, InputConstants.KEY_L);

    // 视角与交互类
    public static final KeyMapping SWITCH_VIEW = key("switch_view", InputConstants.Type.KEYBOARD, InputConstants.KEY_V);
    public static final KeyMapping SWITCH_SCOPE = key("switch_scope", InputConstants.Type.KEYBOARD, InputConstants.KEY_X);
    public static final KeyMapping FREE_CAMERA = key("free_camera", InputConstants.Type.KEYBOARD, InputConstants.KEY_C);
    public static final KeyMapping OPEN_INVENTORY = key("open_inventory", InputConstants.Type.KEYBOARD, InputConstants.KEY_B);
    public static final KeyMapping LEAVE_VEHICLE = key("leave_vehicle", InputConstants.Type.KEYBOARD, InputConstants.KEY_J);
    public static final KeyMapping INSPECT_VEHICLE = key("inspect_vehicle", InputConstants.Type.KEYBOARD, InputConstants.KEY_O);
    public static final KeyMapping OPEN_PARACHUTE = key("open_parachute", InputConstants.Type.KEYBOARD, InputConstants.KEY_SPACE);

    // 座位切换
    public static final KeyMapping CHANGE_SEAT = key("change_seat", InputConstants.Type.KEYBOARD, InputConstants.KEY_GRAVE);

    private static final KeyMapping[] ALL_KEYS = {
            FORWARD, BACKWARD, LEFT, RIGHT, UP, DOWN, LEFT_YAW, RIGHT_YAW, FUNCTIONAL_UP, FUNCTIONAL_DOWN, FUNCTIONAL_LEFT, FUNCTIONAL_RIGHT,
            SHIFT_DOWN, SHIFT_UP, TOGGLE_ENGINE, TOGGLE_LANDING_GEAR, TOGGLE_AIRBRAKE, TOGGLE_HOVER_MODE, TOGGLE_RADAR, TOGGLE_THERMAL_IMAGING,
            MAIN_WEAPON_SHOOT, SECONDARY_WEAPON_SHOOT, SECONDARY_WEAPON_SWITCH, MULTI_WEAPON_SWITCH,
            MAGNIFICATION_CHANGE, FIRE_CONTROL_LOCK, PRESET_COORDINATE_INPUT, DECOY_FLARE_LAUNCH, SMOKE_GRENADE_LAUNCH, TOGGLE_SEEKER, TOGGLE_WEAPON_BAY,
            SWITCH_VIEW, SWITCH_SCOPE, FREE_CAMERA, OPEN_INVENTORY, LEAVE_VEHICLE, INSPECT_VEHICLE, OPEN_PARACHUTE,
            CHANGE_SEAT, TOGGLE_AEROBATIC_SMOKE
    };

    private static KeyMapping key(String name, InputConstants.Type type, int key) {
        return new KeyMapping("key.ywzj_vehicle." + name + ".desc",
                KeyConflictContext.IN_GAME,
                KeyModifier.NONE,
                type,
                key,
                CATEGORY);
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        for (KeyMapping mapping : ALL_KEYS) {
            event.register(mapping);
        }
    }

}

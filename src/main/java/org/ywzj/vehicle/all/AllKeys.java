package org.ywzj.vehicle.all;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import org.ywzj.vehicle.YwzjVehicle;

@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = YwzjVehicle.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class AllKeys {

    // 控制类
    public static final KeyMapping FORWARD = key("forward", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_W);
    public static final KeyMapping BACKWARD = key("backward", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_S);
    public static final KeyMapping LEFT = key("left", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_A);
    public static final KeyMapping RIGHT = key("right", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_D);
    public static final KeyMapping UP = key("up", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SPACE);
    public static final KeyMapping DOWN = key("down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_SHIFT);
    public static final KeyMapping LEFT_YAW = key("left_yaw", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q);
    public static final KeyMapping RIGHT_YAW = key("right_yaw", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_E);
    public static final KeyMapping FUNCTIONAL_UP = key("functional_up", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UP);
    public static final KeyMapping FUNCTIONAL_DOWN = key("functional_down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_DOWN);
    public static final KeyMapping FUNCTIONAL_LEFT = key("functional_left", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT);
    public static final KeyMapping FUNCTIONAL_RIGHT = key("functional_right", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping SHIFT_DOWN = key("shift_down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q);
    public static final KeyMapping SHIFT_UP = key("shift_up", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_E);
    public static final KeyMapping TOGGLE_ENGINE = key("toggle_engine", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I);
    public static final KeyMapping TOGGLE_LANDING_GEAR = key("toggle_landing_gear", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G);
    public static final KeyMapping TOGGLE_AIRBRAKE = key("toggle_airbrake", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_CONTROL);
    public static final KeyMapping TOGGLE_CONTROL_ASSIST = key("toggle_control_assist", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z);
    public static final KeyMapping TOGGLE_RADAR = key("toggle_radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_3);
    public static final KeyMapping TOGGLE_THERMAL_IMAGING = key("toggle_thermal_imaging", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_4);
    public static final KeyMapping TOGGLE_LIGHTS = key("toggle_lights", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_0);
    public static final KeyMapping HORN = key("horn", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y);

    // 武器控制类
    public static final KeyMapping MAIN_WEAPON_SHOOT = key("main_weapon_shoot", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    public static final KeyMapping SECONDARY_WEAPON_SHOOT = key("secondary_weapon_shoot", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_1);
    public static final KeyMapping SECONDARY_WEAPON_SWITCH = key("secondary_weapon_switch", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_2);
    public static final KeyMapping MULTI_WEAPON_SWITCH = key("multi_weapon_switch", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F);
    public static final KeyMapping MAGNIFICATION_CHANGE = key("magnification_change", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    public static final KeyMapping ZEROING_DISTANCE_INCREASE = key("zeroing_distance_increase", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET);
    public static final KeyMapping ZEROING_DISTANCE_DECREASE = key("zeroing_distance_decrease", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET);
    public static final KeyMapping FIRE_CONTROL_LOCK = key("fire_control_lock", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R);
    public static final KeyMapping PRESET_COORDINATE_INPUT = key("preset_coordinate_input", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N);
    public static final KeyMapping DECOY_FLARE_LAUNCH = key("decoy_flare_launch", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT);
    public static final KeyMapping SMOKE_GRENADE_LAUNCH = key("smoke_grenade_launch", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H);
    public static final KeyMapping TOGGLE_SEEKER = key("toggle_seeker", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
    public static final KeyMapping TOGGLE_WEAPON_BAY = key("toggle_weapon_bay", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U);
    public static final KeyMapping TOGGLE_AEROBATIC_SMOKE = key("toggle_aerobatic_smoke", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L);

    // 视角与交互类
    public static final KeyMapping SWITCH_VIEW = key("switch_view", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V);
    public static final KeyMapping SWITCH_SCOPE = key("switch_scope", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X);
    public static final KeyMapping FREE_CAMERA = key("free_camera", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C);
    public static final KeyMapping OPEN_INVENTORY = key("open_inventory", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B);
    public static final KeyMapping LEAVE_VEHICLE = key("leave_vehicle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J);
    public static final KeyMapping INSPECT_VEHICLE = key("inspect_vehicle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O);
    public static final KeyMapping OPEN_PARACHUTE = key("open_parachute", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SPACE);

    // 座位切换
    public static final KeyMapping CHANGE_SEAT = key("change_seat", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT);

    private static final KeyMapping[] ALL_KEYS = {
            FORWARD, BACKWARD, LEFT, RIGHT, UP, DOWN, LEFT_YAW, RIGHT_YAW, FUNCTIONAL_UP, FUNCTIONAL_DOWN, FUNCTIONAL_LEFT, FUNCTIONAL_RIGHT,
            SHIFT_DOWN, SHIFT_UP, TOGGLE_ENGINE, TOGGLE_LANDING_GEAR, TOGGLE_AIRBRAKE, TOGGLE_CONTROL_ASSIST, TOGGLE_RADAR, TOGGLE_THERMAL_IMAGING, TOGGLE_LIGHTS, HORN,
            MAIN_WEAPON_SHOOT, SECONDARY_WEAPON_SHOOT, SECONDARY_WEAPON_SWITCH, MULTI_WEAPON_SWITCH,
            MAGNIFICATION_CHANGE, ZEROING_DISTANCE_INCREASE, ZEROING_DISTANCE_DECREASE, FIRE_CONTROL_LOCK, PRESET_COORDINATE_INPUT,
            DECOY_FLARE_LAUNCH, SMOKE_GRENADE_LAUNCH, TOGGLE_SEEKER, TOGGLE_WEAPON_BAY,
            SWITCH_VIEW, SWITCH_SCOPE, FREE_CAMERA, OPEN_INVENTORY, LEAVE_VEHICLE, INSPECT_VEHICLE, OPEN_PARACHUTE,
            CHANGE_SEAT, TOGGLE_AEROBATIC_SMOKE
    };

    private static KeyMapping key(String name, InputConstants.Type type, int key) {
        return new KeyMapping("key.ywzj_vehicle." + name + ".desc",
                KeyConflictContext.IN_GAME,
                KeyModifier.NONE,
                type,
                key,
                "key.category.ywzj_vehicle");
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        for (KeyMapping mapping : ALL_KEYS) {
            event.register(mapping);
        }
    }

}

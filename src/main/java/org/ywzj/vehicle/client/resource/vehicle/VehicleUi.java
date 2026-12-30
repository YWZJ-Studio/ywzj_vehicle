package org.ywzj.vehicle.client.resource.vehicle;

import com.google.common.io.CharStreams;
import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.mozillaa.javascript.Script;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.custom.ScriptManager;
import org.ywzj.vehicle.custom.serialize.GsonUtil;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * display/vehicle 和 display/sight 的 ui 数组
 * id 指向 assets/&lt;ns&gt;/ui/&lt;path&gt;.html
 * script 和 script_libraries 与动画控制器共用 assets/&lt;ns&gt;/scripts
 * world 的 offset 是面板中心相对载具原点的偏移，width 以格计，rotation 是局部 XYZ 角度
 * screen 由页面的 viewport 和 CSS 定位
 * seat 为乘位部件 id，view 为 operator / scope / third_person
 */
public final class VehicleUi {

    private static final FileToIdConverter PAGES = new FileToIdConverter("ui", ".html");
    private static final Pattern PAGE_SCRIPT = Pattern.compile("(?i)<\\s*script\\b|\\son[\\w-]+\\s*=");
    public ResourceLocation id;
    public Target target;
    public String seat;
    public String view;
    public Vec3 offset = Vec3.ZERO;
    public Vec3 rotation = Vec3.ZERO;
    public float width = 1;
    @SerializedName("max_distance")
    public int maxDistance = 32;
    @SerializedName("depth_test")
    public boolean depthTest = true;
    @SerializedName("script")
    private ResourceLocation scriptId;
    @SerializedName("script_libraries")
    private List<ResourceLocation> libraries;
    public transient String html;
    public transient Script script;

    public enum Target {
        @SerializedName("world") WORLD,
        @SerializedName("screen") SCREEN
    }

    public String templatePath() {
        return "vehicle_ui/" + id.getNamespace() + "/" + id.getPath() + ".html";
    }

    public boolean matches(AbstractVehicle vehicle, LocalVehiclePlayer player) {
        if (player == null || player.vehicle != vehicle) {
            return target == Target.WORLD && seat == null && view == null;
        }
        if (seat != null && (player.seat == null || !seat.equals(player.seat.partUnit.getId()))) {
            return false;
        }
        return view == null || view.equalsIgnoreCase(player.viewType.name());
    }

    public static List<VehicleUi> load(JsonElement entries, ResourceLocation display, ResourceManager resources,
                                       ScriptManager scripts) {
        if (entries == null) {
            return List.of();
        }
        if (!entries.isJsonArray()) {
            YwzjVehicle.LOGGER.warn("Expected a ui array in vehicle display {}", display);
            return List.of();
        }
        List<VehicleUi> result = new ArrayList<>();
        for (JsonElement entry : entries.getAsJsonArray()) {
            try {
                VehicleUi ui = GsonUtil.GSON.fromJson(entry, VehicleUi.class);
                if (ui == null || ui.id == null || ui.target == null) {
                    throw new IllegalArgumentException("Expected id and target (world or screen)");
                }
                if (ui.view != null) {
                    LocalVehiclePlayer.ViewType.valueOf(ui.view.toUpperCase(java.util.Locale.ROOT));
                }
                if (ui.target == Target.WORLD && (!(ui.width > 0) || !Float.isFinite(ui.width)
                        || ui.maxDistance < 1 || !finite(ui.offset) || !finite(ui.rotation))) {
                    throw new IllegalArgumentException("Invalid world panel dimensions or transform");
                }
                try (var reader = resources.openAsReader(PAGES.idToFile(ui.id))) {
                    ui.html = CharStreams.toString(reader);
                }
                if (PAGE_SCRIPT.matcher(ui.html).find()) {
                    throw new IllegalArgumentException("Use the vehicle UI script field instead of page scripts");
                }
                if (ui.scriptId != null) {
                    ui.script = scripts.getScript(ui.scriptId, ui.libraries)
                            .orElseThrow(() -> new IllegalArgumentException("Missing UI script " + ui.scriptId));
                }
                result.add(ui);
            } catch (IOException | RuntimeException e) {
                YwzjVehicle.LOGGER.warn("Failed to load UI {} in vehicle display {}", entry, display, e);
            }
        }
        return List.copyOf(result);
    }

    private static boolean finite(Vec3 vector) {
        return vector != null && Double.isFinite(vector.lengthSqr());
    }

}

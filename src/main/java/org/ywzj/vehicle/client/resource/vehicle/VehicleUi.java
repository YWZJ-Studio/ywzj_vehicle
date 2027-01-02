package org.ywzj.vehicle.client.resource.vehicle;

import com.google.common.io.CharStreams;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.mozillaa.javascript.Script;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.resource.vehicle.VehicleUiPojo.Target;
import org.ywzj.vehicle.custom.ScriptManager;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class VehicleUi {

    private static final FileToIdConverter PAGES = new FileToIdConverter("ui", ".html");
    private static final Pattern PAGE_SCRIPT = Pattern.compile("(?i)<\\s*script\\b|\\son[\\w-]+\\s*=");
    public final ResourceLocation id;
    public final Target target;
    public final String seat;
    public final LocalVehiclePlayer.ViewType view;
    public final Vec3 offset;
    public final Vec3 rotation;
    public final float width;
    public final Float height;
    public final int maxDistance;
    public final boolean depthTest;
    public final String html;
    public final Script script;

    private VehicleUi(VehicleUiPojo pojo, ResourceManager resources, ScriptManager scripts) throws IOException {
        if (pojo.id == null || pojo.target == null) {
            throw new IllegalArgumentException("Expected id and target (world or screen)");
        }
        this.id = pojo.id;
        this.target = pojo.target;
        this.seat = pojo.seat;
        this.view = pojo.view == null ? null : LocalVehiclePlayer.ViewType.valueOf(pojo.view.toUpperCase(Locale.ROOT));
        this.offset = pojo.offset;
        this.rotation = pojo.rotation;
        this.width = pojo.width;
        this.height = pojo.height;
        this.maxDistance = pojo.maxDistance;
        this.depthTest = pojo.depthTest;
        if (target == Target.WORLD && (!(width > 0) || !Float.isFinite(width)
                || (height != null && (!(height > 0) || !Float.isFinite(height)))
                || maxDistance < 1 || !finite(offset) || !finite(rotation))) {
            throw new IllegalArgumentException("Invalid world panel dimensions or transform");
        }
        try (var reader = resources.openAsReader(PAGES.idToFile(id))) {
            this.html = CharStreams.toString(reader);
        }
        if (PAGE_SCRIPT.matcher(html).find()) {
            throw new IllegalArgumentException("Use the vehicle UI script field instead of page scripts");
        }
        this.script = pojo.script == null ? null : scripts.getScript(pojo.script, pojo.scriptLibraries)
                .orElseThrow(() -> new IllegalArgumentException("Missing UI script " + pojo.script));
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
        return view == null || view == player.viewType;
    }

    static List<VehicleUi> load(List<VehicleUiPojo> entries, ResourceLocation display, ResourceManager resources,
                                ScriptManager scripts) {
        if (entries == null || entries.isEmpty()) {
            return List.of();
        }
        List<VehicleUi> result = new ArrayList<>(entries.size());
        for (VehicleUiPojo entry : entries) {
            try {
                result.add(new VehicleUi(entry, resources, scripts));
            } catch (IOException | RuntimeException e) {
                YwzjVehicle.LOGGER.warn("Failed to load UI {} in display {}", entry.id, display, e);
            }
        }
        return List.copyOf(result);
    }

    private static boolean finite(Vec3 vector) {
        return vector != null && Double.isFinite(vector.lengthSqr());
    }

}

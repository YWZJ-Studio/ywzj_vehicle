package org.ywzj.vehicle.client.gui.custom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.parser.HTML;
import com.sighs.apricityui.render.Base;
import com.sighs.apricityui.world.WorldWindow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleUi;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.control.SightControl;

import java.util.LinkedHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(value = Dist.CLIENT)
public final class VehicleUiRenderer {

    private static final Map<AbstractVehicle, VehicleDisplay<?, ?>> visible = new LinkedHashMap<>();
    private static final Map<Key, Panel> panels = new LinkedHashMap<>();
    private static float projectionY;

    private record Key(AbstractVehicle vehicle, VehicleUi ui, SightControl.Reticle reticle) {}

    static {
        Element.register("VEHICLE-CANVAS", VehicleCanvas::new);
    }

    public static void collect(AbstractVehicle vehicle, VehicleDisplay<?, ?> display) {
        visible.put(vehicle, display);
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            visible.clear();
        }
        // AUI 半透明背景会写入深度，需在粒子之后绘制
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        projectionY = event.getProjectionMatrix().m11();
        LocalVehiclePlayer player = LocalVehiclePlayer.instance;
        if (player != null && player.onVehicle() && !visible.containsKey(player.vehicle)) {
            ClientAssetsManager.INSTANCE.getVehicleDisplay(player.vehicle.getDisplayId())
                    .ifPresent(display -> collect(player.vehicle, display));
        }
        for (var entry : visible.entrySet()) {
            AbstractVehicle vehicle = entry.getKey();
            if (vehicle.isRemoved() || vehicle.isDestroyed()) {
                continue;
            }
            for (VehicleUi ui : entry.getValue().getUi()) {
                if (!ui.matches(vehicle, player)) {
                    continue;
                }
                Key key = new Key(vehicle, ui, null);
                Panel panel = panels.computeIfAbsent(key, Panel::new);
                panel.active = true;
                if (ui.target == VehicleUi.Target.WORLD) {
                    panel.draw(event.getPoseStack(), event.getPartialTick(), event);
                }
            }
        }
        visible.clear();
        SightControl sight = player == null ? null : player.getSightControl();
        if (sight != null && sight.display != null) {
            Key key = new Key(player.vehicle, sight.display.getUi(), sight.reticle);
            panels.computeIfAbsent(key, Panel::new).active = true;
        }
        panels.values().removeIf(panel -> {
            if (!panel.active) {
                panel.close();
                return true;
            }
            panel.active = false;
            return false;
        });
    }

    @SubscribeEvent
    public static void onScreen(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui || mc.level == null) {
            return;
        }
        for (Panel panel : panels.values()) {
            if (panel.key.reticle == null && panel.key.ui.target == VehicleUi.Target.SCREEN) {
                panel.draw(event.getGuiGraphics().pose(), event.getPartialTick(), null);
            }
        }
    }

    public static boolean drawSight(GuiGraphics graphics, float partialTick) {
        LocalVehiclePlayer player = LocalVehiclePlayer.instance;
        SightControl sight = player.getSightControl();
        if (sight == null || sight.display == null) {
            return false;
        }
        sight.zeroingOffset = Float.NaN;
        Panel panel = panels.get(new Key(player.vehicle, sight.display.getUi(), sight.reticle));
        if (panel == null) {
            return false;
        }
        graphics.flush();
        Base.pushDepthTest(false);
        try {
            boolean drawn = panel.draw(graphics.pose(), partialTick, null);
            if (drawn && panel.script != null) {
                sight.zeroingOffset = (float) (panel.script.zeroingOffset * graphics.guiHeight() / panel.script.getHeight());
            }
            return drawn;
        } finally {
            Base.popDepthTest();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        visible.clear();
        panels.values().forEach(Panel::close);
        panels.clear();
    }

    private static final class Panel {

        private final Key key;
        private WorldWindow window;
        private Document document;
        private VehicleUiScript script;
        private long scriptGeneration;
        private boolean active;
        private boolean failed;

        private Panel(Key key) {
            this.key = key;
        }

        private void ensureOpen() {
            if (document != null && !document.isDisposed()) {
                return;
            }
            script = null;
            VehicleUi ui = key.ui;
            String path = ui.templatePath();
            if (!ui.html.equals(HTML.getTemple(path))) {
                HTML.putTemple(path, ui.html);
            }
            if (ui.target == VehicleUi.Target.WORLD) {
                window = new WorldWindow(path, Vec3.ZERO, ui.maxDistance);
                window.setMaxDisplayDistance(ui.maxDistance);
                window.setDepthTest(ui.depthTest);
                document = window.document;
            } else {
                document = Document.create(path);
                document.setManuallyRendered(true);
            }
            if (document.body == null) {
                throw new IllegalArgumentException("Missing UI body");
            }
        }

        private boolean draw(PoseStack pose, float partialTick, RenderLevelStageEvent world) {
            if (failed) {
                return false;
            }
            try {
                VehicleUi ui = key.ui;
                AbstractVehicle vehicle = key.vehicle;
                double focalLength;
                VehicleUiScript.WorldProjection projection = null;
                if (world != null) {
                    Quaternionf rotation = vehicle.rotYXZ(partialTick);
                    Vec3 center = vehicle.centerOffset;
                    Vec3 offset = new Vec3(rotation.transform(ui.offset.subtract(center).toVector3f()));
                    Vec3 position = vehicle.position(partialTick).add(center).add(offset);
                    Vec3 camera = world.getCamera().getPosition();
                    if (!position.closerThan(camera, ui.maxDistance)) {
                        return false;
                    }
                    ensureOpen();
                    window.setPosition(position);
                    // 机头朝 +Z，窗口正面朝向机尾
                    window.setOrientation(rotation.rotateYXZ(
                            (float) Math.toRadians(-ui.rotation.y), (float) Math.toRadians(ui.rotation.x),
                            (float) Math.toRadians(ui.rotation.z)).rotateY((float) Math.PI));
                    window.setScale(ui.width / window.getWidth());
                    Quaternionf inverse = new Quaternionf(rotation).conjugate();
                    Vector3f eye = inverse.transform(camera.subtract(position).toVector3f()).div(window.getScale());
                    focalLength = Math.abs(eye.z);
                    projection = new VehicleUiScript.WorldProjection(camera, inverse, eye);
                } else {
                    ensureOpen();
                    focalLength = projectionY * document.getViewport().layoutHeight() * 0.5;
                }
                if (ui.script != null) {
                    if (script == null || scriptGeneration != document.getRefreshGeneration()) {
                        script = new VehicleUiScript(vehicle, document, ui.script, key.reticle);
                        scriptGeneration = document.getRefreshGeneration();
                    }
                    if (!script.update(partialTick, focalLength, projection)) {
                        return false;
                    }
                }
                if (world != null) {
                    PoseStack local = new PoseStack();
                    local.last().pose().set(pose.last().pose());
                    local.last().normal().set(pose.last().normal());
                    window.render(local, world.getProjectionMatrix(), partialTick);
                } else {
                    Base.drawOverlayDocument(pose, document);
                }
                return true;
            } catch (RuntimeException e) {
                failed = true;
                close();
                YwzjVehicle.LOGGER.error("Failed to draw vehicle UI {}", key.ui.id, e);
                return false;
            }
        }

        private void close() {
            if (document != null) {
                document.remove();
            }
            document = null;
            window = null;
            script = null;
        }

    }

}

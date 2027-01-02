package org.ywzj.vehicle.client.gui.custom;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sighs.apricityui.parser.HTML;
import com.sighs.apricityui.world.WorldWindow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.client.render.animation.context.ClientVehicleContext;
import org.ywzj.vehicle.client.resource.vehicle.VehicleUi;
import org.ywzj.vehicle.client.resource.vehicle.VehicleUiPojo.Target;
import org.ywzj.vehicle.entity.vehicle.FixedWingVehicle;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.passenger.WarningReceiver;
import org.ywzj.vehicle.vehicle.weapon.seeker.Radar;

import java.util.LinkedHashMap;
import java.util.List;

final class VehicleUiWarmup {

    private static final int TARGET_SIZE = 128;
    private static final int MAX_DRAW_ATTEMPTS = 3;
    private List<VehicleUi> pages = List.of();
    private int index;
    private Stage stage = Stage.OPEN;
    private WorldWindow window;
    private VehicleUiScript script;
    private int drawAttempts;

    private enum Stage { OPEN, INIT_CANVAS, INIT_SCRIPT, RUN_SCRIPT, DRAW }

    void prepare(List<VehicleUi> candidates) {
        reset();
        var templates = new LinkedHashMap<String, VehicleUi>();
        for (VehicleUi ui : candidates) {
            if (ui.target == Target.WORLD) {
                templates.putIfAbsent(ui.templatePath(), ui);
            }
        }
        pages = templates.values().stream()
                .filter(ui -> "true".equalsIgnoreCase(HTML.findMetaContent(ui.templatePath(), "aui-preload")))
                .toList();
    }

    void reset() {
        closeWindow();
        index = 0;
    }

    void advance(GuiGraphics graphics) {
        if (index >= pages.size()) {
            return;
        }
        if (LocalVehiclePlayer.instance.onVehicle()) {
            closeWindow();
            return;
        }
        VehicleUi ui = pages.get(index);
        try {
            switch (stage) {
                case OPEN -> {
                    window = new WorldWindow(ui.templatePath(), Vec3.ZERO, ui.maxDistance);
                    window.setDepthTest(ui.depthTest);
                    stage = Stage.INIT_CANVAS;
                }
                case INIT_CANVAS -> {
                    for (var element : window.document.getElements()) {
                        if (element instanceof VehicleCanvas canvas) {
                            canvas.getContext("2d").reset();
                        }
                    }
                    stage = ui.script == null ? Stage.DRAW : Stage.INIT_SCRIPT;
                }
                case INIT_SCRIPT -> {
                    script = new VehicleUiScript(previewContext(), window.document, ui.script, null);
                    stage = Stage.RUN_SCRIPT;
                }
                case RUN_SCRIPT -> {
                    script.update(0, script.getWidth(), null);
                    stage = Stage.DRAW;
                }
                case DRAW -> {
                    drawOffscreen(graphics);
                    if (++drawAttempts < MAX_DRAW_ATTEMPTS && hasPendingTextures()) {
                        return;
                    }
                    closeWindow();
                    index++;
                }
            }
        } catch (RuntimeException e) {
            YwzjVehicle.LOGGER.warn("Failed to warm up vehicle UI {}", ui.id, e);
            closeWindow();
            index++;
        }
    }

    private boolean hasPendingTextures() {
        return window.document.getElements().stream()
                .anyMatch(element -> element instanceof VehicleCanvas canvas && !canvas.hasTexture());
    }

    private static ClientVehicleContext<?, ?> previewContext() {
        var vehicle = new FixedWingVehicle(AllEntities.FIXED_WING_VEHICLE.get(), Minecraft.getInstance().level);
        return new ClientVehicleContext<>(vehicle, vehicle.createScriptContext()) {
            @Override
            public Radar.Info getRadar() {
                return new Radar.Info("", "", true, 4096, -60, 60, 0, 0, 90, null);
            }

            @Override
            public WarningReceiver.Info getRwr() {
                return new WarningReceiver.Info(null);
            }
        };
    }

    private void drawOffscreen(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        graphics.flush();
        var target = new TextureTarget(TARGET_SIZE, TARGET_SIZE, true, Minecraft.ON_OSX);
        try {
            target.enableStencil();
            target.bindWrite(true);
            float width = graphics.guiWidth();
            float height = graphics.guiHeight();
            window.setPosition(mc.gameRenderer.getMainCamera().getPosition().add(0, 0, -0.5));
            window.setOrientation(new Quaternionf());
            window.setScale(Math.min(width / window.getWidth(), height / window.getHeight()));
            PoseStack pose = new PoseStack();
            pose.translate(width / 2, height / 2, 0);
            pose.scale(1, -1, 1);
            window.render(pose, new Matrix4f().setOrtho2D(0, width, height, 0), 0);
        } finally {
            target.destroyBuffers();
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    private void closeWindow() {
        if (window != null) {
            window.document.remove();
            window = null;
        }
        script = null;
        stage = Stage.OPEN;
        drawAttempts = 0;
    }

}

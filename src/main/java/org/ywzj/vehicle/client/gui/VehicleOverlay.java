package org.ywzj.vehicle.client.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.minecraft.world.scores.TeamColor;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.joml.Math;
import org.joml.Matrix3x2fStack;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.all.AllKeys;
import org.ywzj.vehicle.client.render.util.Color;
import org.ywzj.vehicle.client.render.util.GuiGeometry;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.message.ServerHitVehicleEvent;
import org.ywzj.vehicle.util.RenderHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.util.VehicleHudText;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.PartUnit;
import org.ywzj.vehicle.vehicle.passenger.WarningReceiver;
import org.ywzj.vehicle.vehicle.pojo.WarnType;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class VehicleOverlay implements GuiLayer {

    public static ConcurrentHashMap<Long, Component> tips = new ConcurrentHashMap<>();

    @Override
    public void render(GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker) {
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        int screenWidth = guiGraphics.guiWidth();
        int screenHeight = guiGraphics.guiHeight();
        renderLookAt(guiGraphics, partialTick);
        LocalVehiclePlayer localVehiclePlayer = LocalVehiclePlayer.instance;
        if (!localVehiclePlayer.onVehicle()) {
            return;
        }
        if (localVehiclePlayer.viewType != LocalVehiclePlayer.ViewType.THIRD_PERSON) {
            renderCompassBar(guiGraphics);
        }
        renderTips(guiGraphics, screenWidth, screenHeight);
    }

    /**
     * 罗盘
     */
    public static void renderCompassBar(GuiGraphicsExtractor guiGraphics) {
        try (VehicleHudLayout layout = VehicleHudLayout.begin(guiGraphics)) {
            float yaw = Minecraft.getInstance().gameRenderer.mainCamera().yRot();

            Matrix3x2fStack poseStack = guiGraphics.pose();
            poseStack.pushMatrix();
            {
                float centerX = layout.width() / 2;
                poseStack.translate((float) (centerX), (float) (32));
                poseStack.pushMatrix();
                {
                    guiGraphics.enableScissor(-120, -2, 120, 40);
                    poseStack.translate((float) (-yaw * 4 - 0.5f), (float) (0));
                    for (int x = -225; x <= 225; x += 5) {
                        switch (x) {
                            case -135, 225 -> renderDirection(guiGraphics, poseStack, x, "NE");
                            case -90 -> renderDirection(guiGraphics, poseStack, x, "E");
                            case -45 -> renderDirection(guiGraphics, poseStack, x, "SE");
                            case 0 -> renderDirection(guiGraphics, poseStack, x, "S");
                            case 45 -> renderDirection(guiGraphics, poseStack, x, "SW");
                            case 90 -> renderDirection(guiGraphics, poseStack, x, "W");
                            case 135, -225 -> renderDirection(guiGraphics, poseStack, x, "NW");
                            case 180, -180 -> renderDirection(guiGraphics, poseStack, x, "N");
                            default -> {
                                if (x % 15 == 0) {
                                    int s = x > 180 ? x - 360 : (x < -180 ? x + 360 : x);
                                    renderDirection(guiGraphics, poseStack, x, s + "");
                                } else {
                                    guiGraphics.verticalLine(x * 4, 0, 6, Color.GREEN);
                                }
                            }
                        }
                    }
                    guiGraphics.disableScissor();
                }
                poseStack.popMatrix();
                GuiGeometry buf = new GuiGeometry(guiGraphics, GuiGeometry.Mode.TRIANGLES);
                buf.addVertex(0, 23, 0).setColor(0, 255, 0, 255);
                buf.addVertex(-3, 29, 0).setColor(0, 255, 0, 255);
                buf.addVertex(3, 29, 0).setColor(0, 255, 0, 255);
                buf.submit();
            }
            poseStack.popMatrix();
        }
    }

    public void renderTips(GuiGraphicsExtractor guiGraphics, int screenWidth, int screenHeight) {
        LocalVehiclePlayer localVehiclePlayer = LocalVehiclePlayer.instance;
        Set<Component> alerts = new LinkedHashSet<>();
        WarningReceiver warningReceiver = localVehiclePlayer.vehicle.warningReceiver;
        if (warningReceiver != null) {
            if (warningReceiver.targets.values().stream().anyMatch(target -> target.warnType() == WarnType.MISSILE_LAUNCH)) {
                alerts.add(Component.translatable("ui.missile_incoming"));
            }
            if (warningReceiver.targets.values().stream().anyMatch(target -> target.warnType() == WarnType.RADAR_LOCK)) {
                alerts.add(Component.translatable("ui.being_locked"));
            }
        }
        if (localVehiclePlayer.lostControl) {
            alerts.add(Component.translatable("ui.lost_control"));
        }
        if (localVehiclePlayer.endureTick > 5
                && (localVehiclePlayer.displayG >= 2 || localVehiclePlayer.displayG <= -1)) {
            alerts.add(Component.translatable("ui.overload", String.format(Locale.ROOT, "%.1f", localVehiclePlayer.displayG)).append("G"));
        }
        if (!localVehiclePlayer.missiles.isEmpty()) {
            alerts.add(Component.translatable("ui.homing").withStyle(ChatFormatting.GREEN));
        }
        long now = System.currentTimeMillis();
        tips.entrySet().removeIf(tip -> now - tip.getKey() >= 3000);
        tips.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue).forEach(alerts::add);
        if (alerts.isEmpty()) {
            return;
        }
        try (VehicleHudLayout layout = VehicleHudLayout.begin(guiGraphics)) {
            float centerX = layout.width() / 2;
            float centerY = VehicleHudLayout.CENTER_Y;
            guiGraphics.pose().pushMatrix();
            try {
                float topY = centerY - 45 - (alerts.size() - 1) * VehicleHudLayout.ROW_HEIGHT * 1.2f;
                guiGraphics.pose().translate((float) (centerX), (float) (topY));
                guiGraphics.pose().scale((float) (1.2f), (float) (1.2f));
                int row = 0;
                for (Component alert : alerts) {
                    VehicleHudText.drawCenteredString(guiGraphics, alert, 0, row * VehicleHudLayout.ROW_HEIGHT, Color.RED);
                    row++;
                }
            } finally {
                guiGraphics.pose().popMatrix();
            }
        }
    }

    private void renderLookAt(GuiGraphicsExtractor guiGraphics, float partialTick) {
        double showVehicleInfoDistance = AllConfigs.server.showVehicleInfoDistance.get();
        if (showVehicleInfoDistance <= 0) {
            return;
        }
        LocalVehiclePlayer instance = LocalVehiclePlayer.instance;
        Player player = instance.getPlayer();
        AbstractVehicle vehicle = instance.lookAtVehicle;
        PartUnit<?> partUnit = instance.lookAtPartUnit;
        if (vehicle != null && vehicle != instance.vehicle) {
            double distance = Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(instance.lookAtVehicle.getEyePosition());
            if (distance > showVehicleInfoDistance) {
                return;
            }
            Matrix3x2fStack poseStack = guiGraphics.pose();
            poseStack.pushMatrix();
            {
                AABB aabb = vehicle.getBoundingBox();
                Vec3 pos = new Vec3(Mth.lerp(partialTick, vehicle.xo, vehicle.getX()),
                        Mth.lerp(partialTick, vehicle.yo, vehicle.getY()) + aabb.maxY - aabb.minY,
                        Mth.lerp(partialTick, vehicle.zo, vehicle.getZ()));
                Vec3 screenPos = VectorUtil.worldToScreen(pos);
                if (screenPos.z >= 0) {
                    float size = (float) Mth.clamp((50 / VectorUtil.fov) * 0.5f * Math.max((512 - distance) / 512, 0.1), 0.66, 1);
                    renderHealth(guiGraphics, screenPos.x, screenPos.y, 90, 5, vehicle, size);
                    Item mainHandItem = player.getMainHandItem().getItem();
                    if (partUnit != null && partUnit.getHealth() >= 0
                            && (AllKeys.INSPECT_VEHICLE.isDown() || mainHandItem == AllItems.REPAIR_TOOL.get() || mainHandItem == AllItems.MODDING_TOOL.get())) {
                        renderPartHealth(guiGraphics, partUnit, partialTick, size);
                    }
                }
            }
            poseStack.popMatrix();
            if (partUnit != null) {
                partUnit.renderTips(guiGraphics);
            }
        }
        if (!VehicleHitIndicatorOverlay.events.isEmpty()) {
            ServerHitVehicleEvent event = VehicleHitIndicatorOverlay.events.get(0);
            Entity hitEntity = player.level().getEntity(event.entityId);
            if (hitEntity == null || hitEntity == vehicle) {
                return;
            }
            if (hitEntity instanceof AbstractVehicle hitVehicle && !hitVehicle.equals(player.getVehicle())) {
                AABB aabb = hitVehicle.getBoundingBox();
                Vec3 pos = new Vec3(Mth.lerp(partialTick, hitVehicle.xo, hitVehicle.getX()),
                        Mth.lerp(partialTick, hitVehicle.yo, hitVehicle.getY()) + aabb.maxY - aabb.minY,
                        Mth.lerp(partialTick, hitVehicle.zo, hitVehicle.getZ()));
                Vec3 screenPos = VectorUtil.worldToScreen(pos);
                if (screenPos.z >= 0) {
                    double distance = Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(hitVehicle.getEyePosition());
                    float size = (float) Mth.clamp((50 / VectorUtil.fov) * 0.5f * Math.max((512 - distance) / 512, 0.1), 0.66, 1);
                    VehicleOverlay.renderHealth(guiGraphics, screenPos.x, screenPos.y, 90, 5, hitVehicle, size);
                }
            }
        }
    }

    public static void renderHealth(GuiGraphicsExtractor guiGraphics, double x, double y, int barWidth, int barHeight, AbstractVehicle vehicle, float size) {
        int nameColor = Color.WHITE;
        Team team = vehicle.getTeam();
        if (team != null) {
            Integer teamColor = team.getColor().map(TeamColor::rgb).orElse(null);
            if (teamColor != null) {
                nameColor = teamColor;
            }
        }
        renderHealth(guiGraphics, x, y, barWidth, barHeight, vehicle.getDisplayName(), nameColor,
                vehicle.getHealth(), vehicle.getMaxHealth(), vehicle.healthO, vehicle.hurtTick,
                vehicle.isDestroyed(), size);
    }

    private static void renderPartHealth(GuiGraphicsExtractor guiGraphics, PartUnit<?> partUnit, float partialTick, float size) {
        int nameColor = Color.WHITE;
        Team team = partUnit.getVehicle().getTeam();
        if (team != null) {
            Integer teamColor = team.getColor().map(TeamColor::rgb).orElse(null);
            if (teamColor != null) {
                nameColor = teamColor;
            }
        }
        VehicleCubeOBB largestCube = partUnit.getLargestCube();
        if (largestCube == null) {
            return;
        }
        Vec3 position = largestCube.position;
        if (position == null) {
            position = new Vec3(largestCube.obb().center());
        } else if (largestCube.positionO != null) {
            position = largestCube.positionO.lerp(position, partialTick);
        }
        Vec3 screenPos = VectorUtil.worldToScreen(position);
        if (screenPos.z < 0) {
            return;
        }
        renderHealth(guiGraphics, screenPos.x, screenPos.y, 60, 4, partUnit.getName(), nameColor,
                partUnit.getHealth(), partUnit.getMaxHealth(), partUnit.healthO, partUnit.hurtTick,
                partUnit.isDestroyed(), size);
    }

    private static void renderHealth(GuiGraphicsExtractor guiGraphics, double x, double y, int barWidth, int barHeight,
                                     Component name, int nameColor, float health, float maxHealth,
                                     float healthO, int hurtTick, boolean destroyed, float size) {
        Matrix3x2fStack poseStack = guiGraphics.pose();
        poseStack.pushMatrix();
        {
            Font font = Minecraft.getInstance().font;
            float barHalfWidth = (float) barWidth / 2;
            float barHalfHeight = (float) barHeight / 2;
            poseStack.translate((float) (x), (float) (y + barHalfHeight - 8));
            poseStack.scale((float) (size), (float) (size));
            guiGraphics.centeredText(font, name, 0, -14, nameColor);
            RenderHelper.fill(guiGraphics, RenderPipelines.GUI, -barHalfWidth, -barHalfHeight, barHalfWidth, barHalfHeight, -512, Color.BG_DARK);
            RenderHelper.fill(guiGraphics, RenderPipelines.GUI, -barHalfWidth - 1, -barHalfHeight, -barHalfWidth, barHalfHeight, -512, Color.GRAY);
            RenderHelper.fill(guiGraphics, RenderPipelines.GUI, barHalfWidth, -barHalfHeight, barHalfWidth + 1, barHalfHeight, -512, Color.GRAY);
            RenderHelper.fill(guiGraphics, RenderPipelines.GUI, -barHalfWidth, -barHalfHeight - 1, barHalfWidth, -barHalfHeight, -512, Color.GRAY);
            RenderHelper.fill(guiGraphics, RenderPipelines.GUI, -barHalfWidth, barHalfHeight, barHalfWidth, barHalfHeight + 1, -512, Color.GRAY);

            float percent = maxHealth > 0 ? Math.max(0, Math.min(1, health / maxHealth)) : 0f;
            float hurtT = Math.max(0f, Math.min(1f, hurtTick / 10f));
            float rawLastPercent = maxHealth > 0 ? Math.max(0, Math.min(1, healthO / maxHealth)) : percent;
            float lastPercent = Mth.lerp(hurtT, percent, rawLastPercent);

            int red, green;
            if (destroyed) {
                red = 255;
                green = 64;
            } else {
                if (percent > 0.5f) {
                    red = (int) (255 * (1.0f - (percent - 0.5f) * 2f));
                    green = 255;
                } else {
                    red = 255;
                    green = (int) (255 * (percent * 2f));
                }
            }
            int barColor = (0xFF << 24) | (red << 16) | (green << 8);

            int filledWidth = (int) (barWidth * percent);
            RenderHelper.fill(guiGraphics, RenderPipelines.GUI, -barHalfWidth, -barHalfHeight, -barHalfWidth + filledWidth, barHalfHeight, -512, barColor);
            int lastFilledWidth = (int) (barWidth * lastPercent);
            if (lastFilledWidth != filledWidth) {
                RenderHelper.fill(
                        guiGraphics, RenderPipelines.GUI,
                        -barHalfWidth + Math.min(filledWidth, lastFilledWidth), -barHalfHeight,
                        -barHalfWidth + Math.max(filledWidth, lastFilledWidth), barHalfHeight,
                        -512, Color.WHITE
                );
            }

            poseStack.pushMatrix();
            {
                String text = String.format("%.0f/%.0f", health, maxHealth);
                poseStack.translate((float) (0), (float) (-3.5));
                RenderHelper.drawCenteredString(guiGraphics, font, text, 0, 0, Color.WHITE);
                float healthDiff = healthO - health;
                if (healthDiff > 0) {
                    RenderHelper.drawCenteredString(guiGraphics, font, "-" + String.format("%.2f", healthDiff), barWidth / 2, 1 + barHeight, Color.RED);
                } else if (healthDiff < 0 && !destroyed) {
                    RenderHelper.drawCenteredString(guiGraphics, font, "+" + String.format("%.2f", -healthDiff), barWidth / 2, 1 + barHeight, Color.GREEN);
                }
            }
            poseStack.popMatrix();
        }
        poseStack.popMatrix();
    }

    public static void renderDirection(GuiGraphicsExtractor graphics, Matrix3x2fStack poseStack, int x, String s) {
        graphics.verticalLine(x * 4, 0, 8, Color.GREEN);
        poseStack.translate((float) (1f), (float) (0));
        VehicleHudText.drawCenteredString(graphics, s, x * 4, 12, Color.GREEN);
        poseStack.translate((float) (-1f), (float) (0));
    }

}

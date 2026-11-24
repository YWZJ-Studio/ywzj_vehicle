package org.ywzj.vehicle.client.gui;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.apache.commons.lang3.StringUtils;
import org.joml.Matrix3x2fStack;
import org.ywzj.vehicle.client.render.util.Color;
import org.ywzj.vehicle.client.render.util.GuiGeometry;
import org.ywzj.vehicle.client.render.util.GuiHelper;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.MissileEntity;
import org.ywzj.vehicle.util.RenderHelper;
import org.ywzj.vehicle.util.VehicleHudText;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.RadarUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.passenger.WarningReceiver;
import org.ywzj.vehicle.vehicle.pojo.WarnType;

import java.util.List;
import java.util.Map;

public class VehicleRadarOverlay implements GuiLayer {

    private static final float INSTRUMENT_SCALE = 1.0f;
    private static final float RWR_RADAR_SPACING = 70;

    @Override
    public void render(GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker) {
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        int screenWidth = guiGraphics.guiWidth();
        int screenHeight = guiGraphics.guiHeight();
        WeaponUnit weaponUnit = LocalVehiclePlayer.instance.getWeaponUnit();
        if (weaponUnit == null) {
            return;
        }
        try (VehicleHudLayout layout = VehicleHudLayout.begin(guiGraphics)) {
            float radarX = layout.upperRightX();
            float radarY = VehicleHudLayout.TELEMETRY_Y
                    + (VehicleHudLayout.ROW_HEIGHT * 3 + VehicleHudText.LINE_HEIGHT) / 2f;
            renderInstruments(guiGraphics, partialTick, weaponUnit, radarX, radarY);
        }
    }

    private void renderInstruments(GuiGraphicsExtractor guiGraphics, float partialTick, WeaponUnit weaponUnit,
                                   float centerX, float radarY) {
        AbstractVehicle vehicle = weaponUnit.getVehicle();
        Matrix3x2fStack poseStack = guiGraphics.pose();
        poseStack.pushMatrix();
        {
            List<RadarUnit> radarUnits = weaponUnit.getRadarUnits();
            if (!radarUnits.isEmpty()) {
                poseStack.translate((float) (centerX - (radarUnits.size() - 1) * 32), (float) (radarY));
                poseStack.scale((float) (INSTRUMENT_SCALE), (float) (INSTRUMENT_SCALE));
                int radarCount = radarUnits.size();
                float radius = radarCount == 1 ? 50.0f : 50.0f / radarCount / 0.6f;
                for (RadarUnit radarUnit : radarUnits) {
                    if (radarUnit.isUiHide() || !radarUnit.isOn()) {
                        continue;
                    }
                    double maxScanDistance = radarUnit.getMaxScanDistance();
                    double yRotMin = radarUnit.getYRotMin();
                    double yRotMax = radarUnit.getYRotMax();
                    double yRotO = radarUnit.yRotO;
                    double yRot = radarUnit.getYRot();
                    int radarColor = Color.RADAR_SECTOR;
                    int lineColor = Color.GREEN;
                    if (yRotMax - yRotMin >= 360) {
                        yRotMin = 0;
                        yRotMax = 360;
                    }
                    double minY = Math.min(0, Math.min(-Math.cos(Math.toRadians(yRotMin)), -Math.cos(Math.toRadians(yRotMax))));
                    double maxY = Math.max(0, Math.max(-Math.cos(Math.toRadians(yRotMin)), -Math.cos(Math.toRadians(yRotMax))));
                    if (Math.ceil(yRotMin / 360) <= Math.floor(yRotMax / 360)) {
                        minY = -1;
                    }
                    if (Math.ceil((yRotMin - 180) / 360) <= Math.floor((yRotMax - 180) / 360)) {
                        maxY = 1;
                    }
                    double visualCenterY = (minY + maxY) * radius / 2;
                    poseStack.translate((float) (0), (float) (-visualCenterY));
                    if (yRotMax - yRotMin < 360) {
                        drawRotatedText(guiGraphics, yRotMin + "°", -8, 0, radius + 8, (float) -yRotMin, Color.GREEN);
                        drawRotatedText(guiGraphics, yRotMax + "°", 8, 0, radius + 8, (float) -yRotMax, Color.GREEN);
                    }
                    drawRadarSector(guiGraphics, 0, 0, radius, (float) yRotMin, (float) yRotMax, 32, radarColor);
                    drawRotatedText(guiGraphics, maxScanDistance + " m", 0, 0, radius + 8, 0, Color.GREEN);
                    // 扫描线
                    if (radarUnit.getLockedEntity() == null) {
                        drawScanLine(guiGraphics, 0, 0, radius, (float) Mth.lerp(partialTick, yRotO, yRot), 0.4f, lineColor);
                    }
                    radarUnit.getDetectedEntities().values().forEach(detectedObject -> {
                        Vec3 v = detectedObject.detectedPosition.subtract(radarUnit.worldRadarPosition());
                        v = radarUnit.worldVecToLocalVec(v);
                        double l = v.length() / maxScanDistance * radius;
                        v = v.normalize().scale(-l);
                        // 目标
                        drawTarget(guiGraphics, v.x, v.z, 1, Color.GREEN, detectedObject, radarUnit);
                        // 锁定线
                        Entity lockedEntity = radarUnit.getLockedEntity();
                        if (lockedEntity != null && lockedEntity == detectedObject.entity) {
                            RenderHelper.drawLine(guiGraphics, v, 0.5f, Color.GREEN, 3, 1);
                        }
                    });
                    poseStack.translate((float) (-radius * Math.sin(yRotMax) * 1.3f), (float) (visualCenterY));
                }
            }
        }
        poseStack.popMatrix();
        // RWR
        WarningReceiver warningReceiver = vehicle.warningReceiver;
        if (warningReceiver != null) {
            poseStack.pushMatrix();
            {
                poseStack.translate((float) (centerX), (float) (radarY - RWR_RADAR_SPACING * INSTRUMENT_SCALE));
                poseStack.scale((float) (INSTRUMENT_SCALE), (float) (INSTRUMENT_SCALE));
                // RWR
                poseStack.pushMatrix();
                {
                    poseStack.scale((float) (0.8f), (float) (0.8f));
                    VehicleHudText.drawCenteredString(guiGraphics, "RWR", 0, -40, Color.GREEN);
                }
                poseStack.popMatrix();
                GuiHelper.drawCircle(guiGraphics, 0, 0, 25, Color.BG_DARK_DIM, 1f, 0, 0);
                GuiHelper.drawCircle(guiGraphics, 0, 0, 3, Color.GREEN, 0.1f, 0, 0);
                GuiHelper.drawCircle(guiGraphics, 0, 0, 25, Color.GREEN, 0.01f, 0, 0);
                GuiHelper.drawCircle(guiGraphics, 0, 0, 20, Color.GREEN, 0.01f, 0, 0);
                for (Map.Entry<Integer, WarningReceiver.WarnTarget> warnTargetEntry : warningReceiver.targets.entrySet()) {
                    Entity entity = LocalVehiclePlayer.instance.getPlayer().level().getEntity(warnTargetEntry.getKey());
                    WarningReceiver.WarnTarget warnTarget = warnTargetEntry.getValue();
                    if (entity == null) {
                        LocalVehiclePlayer.ServerEntity serverEntity = LocalVehiclePlayer.instance.serverEntities.get(warnTargetEntry.getKey());
                        if (serverEntity == null || serverEntity.entity == null) {
                            continue;
                        }
                        entity = serverEntity.entity;
                    }
                    double distance = entity.position().distanceTo(vehicle.position());
                    double scale = Math.min(1, distance / 512);
                    Vec3 direction = vehicle
                            .relativeRotDirection(entity.position().subtract(vehicle.position()), true)
                            .normalize()
                            .scale(scale * -25);
                    poseStack.pushMatrix();
                    {
                        if (warnTarget.warnType() ==  WarnType.RADAR_LOCK || warnTarget.warnType() == WarnType.MISSILE_LAUNCH) {
                            RenderHelper.drawLine(guiGraphics, direction, 0.8f, Color.GREEN, 3, 1);
                        }
                        direction = direction.normalize().scale(scale * 28);
                        poseStack.translate((float) (direction.x), (float) (direction.z));
                        poseStack.scale((float) (0.6f), (float) (0.6f));
                        String info = warnTargetEntry.getValue().info();
                        int color = Color.GREEN;
                        if (warnTarget.warnType() == WarnType.RADAR_SEARCH) {
                            float timeDiff = (float) (System.currentTimeMillis() - warnTarget.receivedTime());
                            float alpha = 1.0f - Math.min(1000f, timeDiff) / 1000f;
                            int alphaInt = Math.max(4, (int) (alpha * 255));
                            color = (alphaInt << 24) | (Color.GREEN & 0x00FFFFFF);
                        }
                        VehicleHudText.drawCenteredString(guiGraphics, StringUtils.isEmpty(info) ? "?" : info, 0, 0, color);
                    }
                    poseStack.popMatrix();
                }
            }
            poseStack.popMatrix();
        }
    }

    public void drawTarget(GuiGraphicsExtractor guiGraphics, double x, double y, int r, int color, RadarUnit.DetectedObject detectedObject, RadarUnit radarUnit) {
        Matrix3x2fStack poseStack = guiGraphics.pose();
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (x - r), (float) (y - r));
            guiGraphics.fill(0, 0, r * 2, r * 2, color);
            if (!(detectedObject.entity instanceof MissileEntity)) {
                guiGraphics.verticalLine(-2, -2, 3, color);
                guiGraphics.verticalLine(3, -2, 3, color);
                Team team = detectedObject.entity.getTeam();
                if (team != null && team.isAlliedTo(LocalVehiclePlayer.instance.getPlayer().getTeam())) {
                    guiGraphics.horizontalLine(-2, 3, -3, color);
                }
            }
            poseStack.translate((float) (1), (float) (1));
            Vec3 velocity = detectedObject.entity.getDeltaMovement();
            if (velocity.length() != 0) {
                Vec3 direction = velocity.normalize().scale(-5);
                direction = radarUnit.worldVecToLocalVec(direction);
                RenderHelper.drawLine(guiGraphics, direction, 0.8f, color, -1, -1);
            }
        }
        poseStack.popMatrix();
    }

    private void drawRotatedText(GuiGraphicsExtractor guiGraphics, String text, int cx, int cy, float r, float angleDeg, int color) {
        float rad = -(float) Math.toRadians(angleDeg + 90);
        float x = cx + (float) Math.cos(rad) * r;
        float y = cy + (float) Math.sin(rad) * r;
        Matrix3x2fStack poseStack = guiGraphics.pose();
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (x), (float) (y));
            poseStack.scale((float) (0.8f), (float) (0.8f));
            VehicleHudText.drawCenteredString(guiGraphics, text, 0, 0, color);
        }
        poseStack.popMatrix();
    }

    /**
     * 绘制扇形区域
     */
    private void drawRadarSector(GuiGraphicsExtractor guiGraphics, int cx, int cy, float r, float startDeg, float endDeg, int segments, int color) {

        GuiGeometry bufferbuilder = new GuiGeometry(guiGraphics, GuiGeometry.Mode.TRIANGLE_FAN);

        // 颜色拆解
        float a = (float)(color >> 24 & 255) / 255.0F;
        float r_col = (float)(color >> 16 & 255) / 255.0F;
        float g = (float)(color >> 8 & 255) / 255.0F;
        float b = (float)(color & 255) / 255.0F;

        // 中心点
        bufferbuilder.addVertex((float)cx, (float)cy, 0).setColor(r_col, g, b, a);

        for (int i = 0; i <= segments; i++) {
            float angle = startDeg + (endDeg - startDeg) * ((float)i / segments);
            float rad = -(float) Math.toRadians(angle + 90);
            float x = cx + (float)Math.cos(rad) * r;
            float y = cy + (float)Math.sin(rad) * r;
            bufferbuilder.addVertex(x, y, 0).setColor(r_col, g, b, a);
        }

        bufferbuilder.submit();
    }

    /**
     * 绘制扫描线
     */
    private void drawScanLine(GuiGraphicsExtractor guiGraphics, int cx, int cy, float r, float angleDeg, float thickness, int color) {

        GuiGeometry bufferbuilder = new GuiGeometry(guiGraphics, GuiGeometry.Mode.QUADS);

        float a = (float)(color >> 24 & 255) / 255.0F;
        float r_col = (float)(color >> 16 & 255) / 255.0F;
        float g = (float)(color >> 8 & 255) / 255.0F;
        float b = (float)(color & 255) / 255.0F;

        // 计算方向弧度
        float rad = (float) Math.toRadians(angleDeg - 90);

        // 方向向量 (cos, sin)
        float dirX = (float) Math.cos(rad);
        float dirY = (float) Math.sin(rad);

        // 垂直向量 (-sin, cos) 用于计算厚度偏移
        float perpX = (float) -Math.sin(rad);
        float perpY = (float) Math.cos(rad);

        float halfWidth = thickness / 2.0f;

        // 四个顶点的坐标逻辑：
        // A: 中心点左偏移 | B: 中心点右偏移
        // C: 终点右偏移   | D: 终点左偏移

        // 点 A (靠近圆心左侧)
        bufferbuilder.addVertex(cx - perpX * halfWidth, cy - perpY * halfWidth, 0).setColor(r_col, g, b, a);
        // 点 B (靠近圆心右侧)
        bufferbuilder.addVertex(cx + perpX * halfWidth, cy + perpY * halfWidth, 0).setColor(r_col, g, b, a);
        // 点 C (靠近边缘右侧)
        bufferbuilder.addVertex(cx + dirX * r + perpX * halfWidth, cy + dirY * r + perpY * halfWidth, 0).setColor(r_col, g, b, a);
        // 点 D (靠近边缘左侧)
        bufferbuilder.addVertex(cx + dirX * r - perpX * halfWidth, cy + dirY * r - perpY * halfWidth, 0).setColor(r_col, g, b, a);

        bufferbuilder.submit();
    }

}

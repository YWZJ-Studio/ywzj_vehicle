package org.ywzj.vehicle.client.gui;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Math;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.client.render.RenderScene;
import org.ywzj.vehicle.client.render.util.Color;
import org.ywzj.vehicle.client.render.util.GuiModelPreview;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.message.ServerHitVehicleEvent;
import org.ywzj.vehicle.util.VehicleHudText;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(value = Dist.CLIENT)
public class VehicleHitIndicatorOverlay implements GuiLayer {

    private static final Identifier HIT_COMMON = YwzjVehicle.modLocation("textures/ui/hit_common.png");
    private static final Identifier HIT_VEHICLE = YwzjVehicle.modLocation("textures/ui/hit_vehicle.png");
    private static final float MAX_OFFSET = 0.6f;
    private static final long KEEP_TIME = 300;
    private static boolean hitVehicle;
    private static long hitTimestamp = -1L;
    private static long killTimestamp = -1L;
    public static List<ServerHitVehicleEvent> events = new ArrayList<>();
    public static long lastHitTime = System.currentTimeMillis();

    @SubscribeEvent(receiveCanceled = true)
    public static void onRenderOverlay(RenderGuiLayerEvent.Pre event) {
        if (Minecraft.getInstance().gui.hud.isHidden()) {
            return;
        }
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)) {
            renderHitMarker(event.getGuiGraphics(), event.getPartialTick().getGameTimeDeltaPartialTick(true));
        }
    }

    @Override
    public void render(GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker) {
        int screenWidth = guiGraphics.guiWidth();
        int screenHeight = guiGraphics.guiHeight();
        if (!AllConfigs.common.hitIndicator.get()) {
            return;
        }
        if (System.currentTimeMillis() - lastHitTime > 3000) {
            events.clear();
        }
        if (events.isEmpty()) {
            return;
        }
        Player player = LocalVehiclePlayer.instance.getPlayer();
        if (player == null) {
            return;
        }
        int entityId = events.get(0).entityId;
        Entity entity = player.level().getEntity(entityId);
        if (entity == null) {
            LocalVehiclePlayer.ServerEntity serverEntity = LocalVehiclePlayer.instance.serverEntities.get(entityId);
            if (serverEntity == null || serverEntity.entity == null) {
                return;
            }
            entity = serverEntity.entity;
        }
        ServerHitVehicleEvent topEvent = events.get(0);
        double damage = events.stream().mapToDouble(event -> event.damage).sum();
        Vec3 viewVec = topEvent.hitPosition.subtract(entity.position());
        float scale;
        if (entity instanceof AbstractVehicle vehicle) {
            scale = (float) Math.min(10, 8 / vehicle.getStructureLength() * 10);
        } else {
            scale = (float) Math.min(10, 48 / entity.getBoundingBox().getSize());
        }
        float pitch = (float) Math.toDegrees(Math.atan2(-viewVec.y, Math.sqrt(viewVec.x * viewVec.x + viewVec.z * viewVec.z)));
        float yaw = (float) Math.toDegrees(Math.atan2(viewVec.x, viewVec.z));
        guiGraphics.pose().pushMatrix();
        {
            double modelX = screenWidth - (double) screenWidth / 8;
            double modelY = (double) screenHeight / 2;
            guiGraphics.pose().translate((float) (modelX), (float) (modelY + (double) screenHeight / 5));
            VehicleHudText.drawCenteredString(guiGraphics, topEvent.message, 0, -55, Color.WHITE);
            VehicleHudText.drawCenteredString(guiGraphics, String.format("-%.2f", damage), 0, -45, Color.RED);

            Entity finalEntity = entity;
            GuiModelPreview.render(guiGraphics, (poseStack, buffers) -> {
                poseStack.rotate(Axis.XP.rotationDegrees(pitch + 180));
                poseStack.rotate(Axis.YP.rotationDegrees(yaw));
                poseStack.scale(scale, scale, -scale);
                RenderScene.entity(poseStack, buffers, finalEntity, 1.0f, 15728880);
                for (ServerHitVehicleEvent hitVehicleEvent : events) {
                    Vec3 start = hitVehicleEvent.hitPosition.subtract(finalEntity.position());
                    Vec3 end = start.subtract(hitVehicleEvent.hitVector.normalize().scale(3));
                    renderRedLine(poseStack, buffers, start, end);
                }
            });
        }
        guiGraphics.pose().popMatrix();
    }

    private void renderRedLine(PoseStack pose, GeometryBufferSource bufferSource, Vec3 start, Vec3 end) {
        Matrix4f matrix = pose.last().pose();
        VertexConsumer lineConsumer = bufferSource.getBuffer(RenderTypes.lines());
        float r = 1.0f, g = 0.0f, b = 0.0f, a = 1.0f;
        float offset = 0.01f;
        Vec3 direction = end.subtract(start).normalize();
        for (int i = -1; i <= 2; i++) {
            for (int j = -1; j <= 2; j++) {
                lineConsumer.addVertex(matrix, (float) (start.x + i * offset), (float) start.y, (float) (start.z + j * offset))
                        .setColor(r, g, b, a)
                        .setNormal(pose.last(), (float) direction.x, (float) direction.y, (float) direction.z)
                        .setLineWidth(1);
                lineConsumer.addVertex(matrix, (float) (end.x + i * offset), (float) end.y, (float) (end.z + j * offset))
                        .setColor(r, g, b, a)
                        .setNormal(pose.last(), (float) direction.x, (float) direction.y, (float) direction.z)
                        .setLineWidth(1);
            }
        }
    }

    private static void renderHitMarker(GuiGraphicsExtractor graphics, float partialTick) {
        long remainHitTime = System.currentTimeMillis() - hitTimestamp;
        long remainKillTime = System.currentTimeMillis() - killTimestamp;
        float fadeTime;
        float diffusion = 1f;
        boolean kill = false;
        if (remainKillTime > KEEP_TIME) {
            if (remainHitTime > KEEP_TIME) {
                return;
            } else {
                fadeTime = remainHitTime;
            }
        } else {
            fadeTime = remainKillTime;
            diffusion = 2f;
            kill = true;
        }
        float progress = fadeTime / ((float) KEEP_TIME * diffusion);
        progress = Math.min(progress, 1.0f);
        float eased = 1.0f - (float) java.lang.Math.pow(1.0f - progress, 3);
        float offset = eased * MAX_OFFSET * diffusion;
        float alpha = 1.0f - (float) java.lang.Math.pow(progress, 1.5);

        float scale = 2f;
        int size = (int) (16 * scale);
        int sizeHalf = size / 2;

        LocalVehiclePlayer instance = LocalVehiclePlayer.instance;
        Player player = instance.getPlayer();
        if (player == null || !player.isAlive()) {
            return;
        }
        WeaponUnit weaponUnit = instance.getWeaponUnit();
        if (weaponUnit == null) {
            return;
        }
        Vec3 aimScreenPos = VehicleAimAtOverlay.aimScreenPosition(weaponUnit, partialTick);
        if (aimScreenPos.z < 0) {
            return;
        }
        double x = aimScreenPos.x - sizeHalf;
        double y = aimScreenPos.y - sizeHalf;

        Matrix3x2fStack poseStack = graphics.pose();
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (x), (float) (y));

            int tint = ARGB.colorFromFloat(alpha, 1, kill ? 0 : 1, kill ? 0 : 1);

            Identifier hitMarker = hitVehicle ? HIT_VEHICLE : HIT_COMMON;

            // 左上
            poseStack.pushMatrix();
            poseStack.translate((float) (-offset), (float) (-offset));
            graphics.blit(RenderPipelines.GUI_TEXTURED, hitMarker, 0, 0, 0, 0, sizeHalf, sizeHalf, size, size, tint);
            poseStack.popMatrix();

            // 右上
            poseStack.pushMatrix();
            poseStack.translate((float) (sizeHalf + offset), (float) (-offset));
            graphics.blit(RenderPipelines.GUI_TEXTURED, hitMarker, 0, 0, sizeHalf, 0, sizeHalf, sizeHalf, size, size, tint);
            poseStack.popMatrix();

            // 左下
            poseStack.pushMatrix();
            poseStack.translate((float) (-offset), (float) (sizeHalf + offset));
            graphics.blit(RenderPipelines.GUI_TEXTURED, hitMarker, 0, 0, 0, sizeHalf, sizeHalf, sizeHalf, size, size, tint);
            poseStack.popMatrix();

            // 右下
            poseStack.pushMatrix();
            poseStack.translate((float) (sizeHalf + offset), (float) (sizeHalf + offset));
            graphics.blit(RenderPipelines.GUI_TEXTURED, hitMarker, 0, 0, sizeHalf, sizeHalf, sizeHalf, sizeHalf, size, size, tint);
            poseStack.popMatrix();

        }
        poseStack.popMatrix();
    }

    public static void markHitTimestamp(boolean hitVehicle, boolean kill) {
        if (kill) {
            VehicleHitIndicatorOverlay.killTimestamp = System.currentTimeMillis();
        } else {
            VehicleHitIndicatorOverlay.hitTimestamp = System.currentTimeMillis();
        }
        VehicleHitIndicatorOverlay.hitVehicle = hitVehicle;
    }

}

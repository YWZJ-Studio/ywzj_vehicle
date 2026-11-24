package org.ywzj.vehicle.util;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.gui.VehicleHudLayout;
import org.ywzj.vehicle.client.render.util.GuiGeometry;
import org.ywzj.vehicle.client.render.util.GuiHelper;

import java.util.ArrayList;
import java.util.List;

public class RenderHelper {

    public record TipRow(Component text, boolean selected) {}

    // 仅客户端使用。
    public static void renderTipsPanel(GuiGraphicsExtractor graphics, Component title, List<TipRow> rows, List<Component> hints) {
        Font font = Minecraft.getInstance().font;
        try (VehicleHudLayout layout = VehicleHudLayout.begin(graphics)) {
            float textWidth = font.width(title.getString());
            for (TipRow row : rows) {
                textWidth = Math.max(textWidth, font.width(row.text().getString()));
            }
            for (Component hint : hints) {
                textWidth = Math.max(textWidth, font.width(hint) * 0.75f);
            }
            float maxWidth = Math.min(216, layout.width() - 36);
            float width = Math.min(Mth.ceil(textWidth) + 12, maxWidth);
            if (width <= 12) {
                return;
            }
            int contentWidth = (int) (width - 12);
            List<FormattedCharSequence> hintLines = new ArrayList<>();
            for (Component hint : hints) {
                hintLines.addAll(font.split(hint, (int) (contentWidth / 0.75f)));
            }
            float headerHeight = font.lineHeight + 12;
            float bodyHeight = rows.isEmpty() ? 0 : 6 + rows.size() * 14;
            float hintLineHeight = (font.lineHeight + 3) * 0.75f;
            float footerHeight = hintLines.isEmpty() ? 0 : 12 + hintLines.size() * hintLineHeight;
            float height = headerHeight + bodyHeight + footerHeight;
            float scale = Math.min(1, (VehicleHudLayout.HEIGHT - 36) / height);
            float left = Mth.clamp(layout.width() / 2 + 32, 18, layout.width() - 18 - width * scale);
            float top = Mth.clamp(VehicleHudLayout.HEIGHT / 2 - height * scale / 2,
                    18, VehicleHudLayout.HEIGHT - 18 - height * scale);
            float stroke = VehicleHudLayout.HEIGHT / Math.max(1, Minecraft.getInstance().getWindow().getHeight()) / scale;
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate((float) (left), (float) (top));
                graphics.pose().scale((float) (scale), (float) (scale));
                fill(graphics, RenderPipelines.GUI, 0, 0, width, height, 0, 0x80404040);
                fill(graphics, RenderPipelines.GUI, 0, 0, width, stroke, 0, 0xFFF2F2F2);
                fill(graphics, RenderPipelines.GUI, 0, height - stroke, width, height, 0, 0xFFF2F2F2);
                fill(graphics, RenderPipelines.GUI, 0, 0, stroke, height, 0, 0xFFF2F2F2);
                fill(graphics, RenderPipelines.GUI, width - stroke, 0, width, height, 0, 0xFFF2F2F2);
                VehicleHudText.drawString(graphics, VehicleHudText.truncate(title.getString(), contentWidth),
                        6, 6, 0xFFF2F2F2);
                fill(graphics, RenderPipelines.GUI, 0, headerHeight, width, headerHeight + stroke, 0, 0xFFF2F2F2);

                float rowTop = headerHeight + 3f;
                for (TipRow row : rows) {
                    if (row.selected()) {
                        fill(graphics, RenderPipelines.GUI, stroke, rowTop, width - stroke, rowTop + 12, 0, 0xFFF2F2F2);
                    }
                    VehicleHudText.drawString(graphics, VehicleHudText.truncate(row.text().getString(), contentWidth),
                            6, rowTop + 2, row.selected() ? 0xFF161616 : 0xFFF2F2F2, !row.selected());
                    rowTop += 14;
                }
                float footerTop = headerHeight + bodyHeight;
                if (!rows.isEmpty() && !hintLines.isEmpty()) {
                    fill(graphics, RenderPipelines.GUI, 0, footerTop, width, footerTop + stroke, 0, 0xFFF2F2F2);
                }
                graphics.pose().pushMatrix();
                try {
                    graphics.pose().translate((float) (6), (float) (footerTop + 6));
                    graphics.pose().scale((float) (0.75f), (float) (0.75f));
                    for (int index = 0; index < hintLines.size(); index++) {
                        graphics.text(font, hintLines.get(index), 0, index * (font.lineHeight + 3), 0xFFB8B8B8, true);
                    }
                } finally {
                    graphics.pose().popMatrix();
                }
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    public static void drawCenteredString(GuiGraphicsExtractor guiGraphics, Font pFont, String pText, int pX, int pY, int pColor) {
        guiGraphics.text(pFont, pText, pX - pFont.width(pText) / 2, pY, pColor, false);
    }

    public static void drawCircle(GuiGraphicsExtractor guiGraphics, int cx, int cy, int radius, int color) {
        GuiHelper.drawArc(guiGraphics, cx, cy, radius, 0.5f, 0, 1, color);
    }

    public static void drawCross(GuiGraphicsExtractor guiGraphics, int x, int y, int size, int color) {
        Matrix3x2fStack poseStack = guiGraphics.pose();
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (0), (float) (-0.5));
            poseStack.rotate((float) Math.toRadians(45));
            int half = size / 2;
            // 横线
            guiGraphics.horizontalLine(x - half + 1, x + half - 1, y, color);
            // 竖线
            guiGraphics.verticalLine(x, y - half, y + half, color);
        }
        poseStack.popMatrix();
    }

    public static void drawCrossHollow(GuiGraphicsExtractor guiGraphics, int x, int y, int size, int gap, int color) {
        int half = size / 2;
        int gapHalf = gap / 2;
        guiGraphics.horizontalLine(x - half + 1, x - gapHalf - 1, y, color);
        guiGraphics.horizontalLine(x + gapHalf + 1, x + half - 1, y, color);
        guiGraphics.verticalLine(x, y - half, y - gapHalf, color);
        guiGraphics.verticalLine(x, y + gapHalf, y + half, color);
    }

    public static void drawSquare(GuiGraphicsExtractor guiGraphics, int x, int y, int size, int color) {
        int half = size / 2;
        int left = x - half;
        int right = x + half;
        int top = y - half;
        int bottom = y + half;
        // 上下边
        guiGraphics.horizontalLine(left, right, top, color);
        guiGraphics.horizontalLine(left, right, bottom, color);
        // 左右边
        guiGraphics.verticalLine(left, top, bottom, color);
        guiGraphics.verticalLine(right, top, bottom, color);
    }

    public static void drawSquareCorners(GuiGraphicsExtractor guiGraphics, int x, int y, int size, int corner, int color) {
        int half = size / 2;
        int left = x - half;
        int right = x + half;
        int top = y - half;
        int bottom = y + half;

        // 左上
        guiGraphics.horizontalLine(left, left + corner, top, color);
        guiGraphics.verticalLine(left, top, top + corner, color);

        // 右上
        guiGraphics.horizontalLine(right - corner, right, top, color);
        guiGraphics.verticalLine(right, top, top + corner, color);

        // 左下
        guiGraphics.horizontalLine(left, left + corner, bottom, color);
        guiGraphics.verticalLine(left, bottom - corner, bottom, color);

        // 右下
        guiGraphics.horizontalLine(right - corner, right, bottom, color);
        guiGraphics.verticalLine(right, bottom - corner, bottom, color);
    }

    public static void drawRectByCorner(GuiGraphicsExtractor guiGraphics, int left, int right, int top, int bottom, int color, float scale) {
        int cx = (left + right) / 2;
        int cy = (top + bottom) / 2;
        int halfW = Math.round((right - left) * 0.5f * scale);
        int halfH = Math.round((bottom - top) * 0.5f * scale);
        left = cx - halfW;
        right = cx + halfW;
        top = cy - halfH;
        bottom = cy + halfH;
        // 上下
        guiGraphics.horizontalLine(left, right, top, color);
        guiGraphics.horizontalLine(left, right, bottom, color);
        // 左右
        guiGraphics.verticalLine(left, top, bottom, color);
        guiGraphics.verticalLine(right, top, bottom, color);
    }

    public static void drawRect(GuiGraphicsExtractor guiGraphics, int x, int y, int width, int height, int color, float scale) {
        int halfW = Math.round(width * 0.5f * scale);
        int halfH = Math.round(height * 0.5f * scale);
        int left = x - halfW;
        int right = x + halfW;
        int top = y - halfH;
        int bottom = y + halfH;
        // 上下边
        guiGraphics.horizontalLine(left, right, top, color);
        guiGraphics.horizontalLine(left, right, bottom, color);
        // 左右边
        guiGraphics.verticalLine(left, top, bottom, color);
        guiGraphics.verticalLine(right, top, bottom, color);
    }

    public static void drawCrossDiagonal(GuiGraphicsExtractor guiGraphics, int x, int y, int size, int thickness, int color) {
        int gap = 3;
        int len = size / 2;
        Matrix3x2fStack poseStack = guiGraphics.pose();
        // 中心点
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (x), (float) (y));
            guiGraphics.fill(x - 1, y - 1, x + 1, y + 1, color);
        }
        poseStack.popMatrix();
        // \ 方向 (45°)
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (x), (float) (y - 0.5));
            poseStack.translate(0, 0.5f).rotate((float) Math.toRadians(45)).translate(0, -0.5f);
            guiGraphics.fill(gap, -thickness / 2, gap + len, thickness - thickness / 2, color);
            guiGraphics.fill(-gap - len, -thickness / 2, -gap, thickness - thickness / 2, color);
        }
        poseStack.popMatrix();
        // / 方向 (-45°)
        poseStack.pushMatrix();
        {
            poseStack.translate((float) (x), (float) (y - 0.5));
            poseStack.translate(0, 0.5f).rotate((float) Math.toRadians(-45)).translate(0, -0.5f);
            guiGraphics.fill(gap, -thickness / 2, gap + len, thickness - thickness / 2, color);
            guiGraphics.fill(-gap - len, -thickness / 2, -gap, thickness - thickness / 2, color);
        }
        poseStack.popMatrix();
    }

    public static void drawLine(GuiGraphicsExtractor guiGraphics, Vec3 v, float thickness, int color, float dashLength, float gapLength) {
        float vx = (float) v.x;
        float vy = (float) v.z;
        float totalLen = (float) Math.sqrt(vx * vx + vy * vy);
        if (totalLen < 0.001f) {
            return;
        }
        if (dashLength < 0) {
            dashLength = totalLen;
            gapLength = totalLen;
        }

        float dx = vx / totalLen;
        float dy = vy / totalLen;
        float nx = -dy * (thickness / 2f);
        float ny = dx * (thickness / 2f);

        GuiGeometry bb = new GuiGeometry(guiGraphics, GuiGeometry.Mode.QUADS);

        float a = (color >> 24 & 255) / 255f;
        float rc = (color >> 16 & 255) / 255f;
        float gc = (color >> 8 & 255) / 255f;
        float bc = (color & 255) / 255f;

        for (float cur = 0; cur < totalLen; cur += dashLength + gapLength) {
            float end = Math.min(cur + dashLength, totalLen);

            float xStart = dx * cur;
            float yStart = dy * cur;
            float xEnd = dx * end;
            float yEnd = dy * end;

            bb.addVertex(xStart - nx, yStart - ny, 0).setColor(rc, gc, bc, a);
            bb.addVertex(xStart + nx, yStart + ny, 0).setColor(rc, gc, bc, a);
            bb.addVertex(xEnd + nx, yEnd + ny, 0).setColor(rc, gc, bc, a);
            bb.addVertex(xEnd - nx, yEnd - ny, 0).setColor(rc, gc, bc, a);
        }

        bb.submit();
    }

    /**
     * Fills a rectangle with the specified color and z-level using the given render type and coordinates as the
     * boundaries.
     *
     * @param pRenderType the render type to use.
     * @param pMinX       the minimum x-coordinate of the rectangle.
     * @param pMinY       the minimum y-coordinate of the rectangle.
     * @param pMaxX       the maximum x-coordinate of the rectangle.
     * @param pMaxY       the maximum y-coordinate of the rectangle.
     * @param pZ          the z-level of the rectangle.
     * @param pColor      the color to fill the rectangle with.
     */
    public static void fill(GuiGraphicsExtractor guiGraphics, RenderPipeline pipeline, float pMinX, float pMinY, float pMaxX, float pMaxY, float pZ, int pColor) {
        GuiGeometry mesh = new GuiGeometry(guiGraphics, GuiGeometry.Mode.QUADS);
        mesh.addVertex(pMinX, pMinY, 0).setColor(pColor);
        mesh.addVertex(pMinX, pMaxY, 0).setColor(pColor);
        mesh.addVertex(pMaxX, pMaxY, 0).setColor(pColor);
        mesh.addVertex(pMaxX, pMinY, 0).setColor(pColor);
        mesh.submit();
    }

    public static void renderArrow3D(PoseStack poseStack, GeometryBufferSource bufferSource, float w, float h, int r, int g, int b, int a) {
        poseStack.pushPose();
        {
            long time = System.currentTimeMillis();
            float bounce = (float) Math.sin((time % 1000L) / 1000.0f * Math.PI * 2) * 0.1f;
            float hoverHeight = 0.8f;
            poseStack.translate(0, hoverHeight + bounce, 0);

            float spin = (time % 2000L) / 2000.0f * 360.0f;
            poseStack.rotateAround(Axis.YP.rotationDegrees(spin), 0, 0, 0);
            Identifier whiteTexture = YwzjVehicle.resourceLocation("textures/misc/white.png");
            VertexConsumer arrowBuilder = bufferSource.getBuffer(RenderTypes.entityCutout(whiteTexture));
            PoseStack.Pose poseEntry = poseStack.last();
            Matrix4f pose = poseEntry.pose();
            int light = 15728880;
            // 前面
            RenderHelper.renderSolidQuad(arrowBuilder, pose, poseEntry, 0, 0, 0,   w, h, w,  -w, h, w,  -w, h, w,  r, g, b, a, light);
            // 后面
            RenderHelper.renderSolidQuad(arrowBuilder, pose, poseEntry, 0, 0, 0,  -w, h, -w,  w, h, -w,  w, h, -w, r, g, b, a, light);
            // 左面
            RenderHelper.renderSolidQuad(arrowBuilder, pose, poseEntry, 0, 0, 0,  -w, h, w,  -w, h, -w, -w, h, -w, r, g, b, a, light);
            // 右面
            RenderHelper.renderSolidQuad(arrowBuilder, pose, poseEntry, 0, 0, 0,   w, h, -w,  w, h, w,   w, h, w,  r, g, b, a, light);
            // 顶面 (封口)
            RenderHelper.renderSolidQuad(arrowBuilder, pose, poseEntry, -w, h, -w, -w, h, w,   w, h, w,   w, h, -w, r, g, b, a, light);
        }
        poseStack.popPose();
    }

    /**
     * 绘制用于纯色渲染的四边形/三角形面片
     */
    public static void renderSolidQuad(VertexConsumer builder, Matrix4f pose, PoseStack.Pose poseEntry,
                                 float x1, float y1, float z1, float x2, float y2, float z2,
                                 float x3, float y3, float z3, float x4, float y4, float z4,
                                 int r, int g, int b, int a, int light) {
        // 强制绑定到 UV(0, 0) 来获取贴图单色（搭配纯白贴图即可实现纯色渲染）
        builder.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setUv2(light & 0xFFFF, light >> 16 & 0xFFFF).setNormal(poseEntry, 0, 1, 0);
        builder.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setUv2(light & 0xFFFF, light >> 16 & 0xFFFF).setNormal(poseEntry, 0, 1, 0);
        builder.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setUv2(light & 0xFFFF, light >> 16 & 0xFFFF).setNormal(poseEntry, 0, 1, 0);
        builder.addVertex(pose, x4, y4, z4).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setUv2(light & 0xFFFF, light >> 16 & 0xFFFF).setNormal(poseEntry, 0, 1, 0);
    }

}

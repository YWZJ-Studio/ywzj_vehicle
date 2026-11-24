package org.ywzj.vehicle.client.render.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

public class GuiHelper {

    public static void drawCircle(GuiGraphicsExtractor graphics, float x, float y, float radius, int color, float thickness, float progress) {
        drawCircle(graphics, x, y, radius, color, thickness, 0, progress);
    }

    public static void drawCircle(GuiGraphicsExtractor graphics, float x, float y, float radius, int color, float thickness, float start, float end) {
        drawArc(graphics, x, y, radius, 2 * radius * thickness, start, end == start ? start + 1 : end, color);
    }

    public static String truncateText(Font font, String text, int maxPx) {
        if (font.width(text) <= maxPx) return text;
        String ellipsis = "..";
        int ellW = font.width(ellipsis);
        while (!text.isEmpty() && font.width(text) + ellW > maxPx) {
            text = text.substring(0, text.length() - 1);
        }
        return text + ellipsis;
    }

    public static void drawArc(GuiGraphicsExtractor graphics, float cx, float cy, float radius, float thickness,
                               float start, float end, int color) {
        if (end <= start || radius <= 0 || thickness <= 0) return;
        float inner = Math.max(0, radius - thickness);
        float scale = (float) (Math.hypot(graphics.pose().m00(), graphics.pose().m01())
                * Minecraft.getInstance().getWindow().getGuiScale());
        float feather = Math.min((radius - inner) * 0.5f, 0.5f / Math.max(0.001f, scale));
        float[] radii = { radius, radius - feather, inner + feather, inner };
        int[] colors = { color & 0xFFFFFF, color, color, inner == 0 ? color : color & 0xFFFFFF };
        GuiGeometry mesh = new GuiGeometry(graphics, GuiGeometry.Mode.QUADS);
        int segments = Math.max(8, (int) Math.ceil(192 * (end - start)));
        for (int i = 0; i < segments; i++) {
            double angle0 = (start + (end - start) * i / segments) * Math.PI * 2 - Math.PI / 2;
            double angle1 = (start + (end - start) * (i + 1) / segments) * Math.PI * 2 - Math.PI / 2;
            for (int band = 0; band < 3; band++) {
                vertex(mesh, cx, cy, radii[band], angle0, colors[band]);
                vertex(mesh, cx, cy, radii[band + 1], angle0, colors[band + 1]);
                vertex(mesh, cx, cy, radii[band + 1], angle1, colors[band + 1]);
                vertex(mesh, cx, cy, radii[band], angle1, colors[band]);
            }
        }
        mesh.submit();
    }

    private static void vertex(GuiGeometry mesh, float x, float y, float radius, double angle, int color) {
        mesh.addVertex(x + (float) Math.cos(angle) * radius, y + (float) Math.sin(angle) * radius, 0).setColor(color);
    }

    public static void drawOpticalScope(GuiGraphicsExtractor graphics, int width, int height, Identifier texture, float scale) {
        if (width <= 0 || height <= 0) return;
        if (texture != null) {
            var image = Minecraft.getInstance().getTextureManager().getTexture(texture).getTexture();
            int imageWidth = image.getWidth(0);
            int imageHeight = image.getHeight(0);
            float fit = Math.min((float) width / imageWidth, (float) height / imageHeight) * scale;
            int drawWidth = Math.max(1, Math.round(imageWidth * fit));
            int drawHeight = Math.max(1, Math.round(imageHeight * fit));
            int left = (width - drawWidth) / 2;
            int top = (height - drawHeight) / 2;
            if (left > 0) graphics.fill(0, 0, left, height, 0xFF000000);
            if (left + drawWidth < width) graphics.fill(left + drawWidth, 0, width, height, 0xFF000000);
            if (top > 0) graphics.fill(0, 0, width, top, 0xFF000000);
            if (top + drawHeight < height) graphics.fill(0, top + drawHeight, width, height, 0xFF000000);
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, left, top, 0, 0, drawWidth, drawHeight,
                    imageWidth, imageHeight, imageWidth, imageHeight);
            return;
        }
        float size = Math.min(width, height);
        float radius = 0.46f * size;
        float feather = 0.025f * size;
        float outside = (float) Math.hypot(width, height);
        GuiGeometry mesh = new GuiGeometry(graphics, GuiGeometry.Mode.QUADS);
        // 使用 GUI 几何绘制原有镜片雾化、柔边遮罩和十字线。
        for (int band = 0; band < 18; band++) {
            float r0 = band == 0 ? 0 : band == 1 ? radius - feather : radius - feather + feather * (band - 1) / 16;
            float r1 = band == 0 ? radius - feather : band == 17 ? outside : radius - feather + feather * band / 16;
            for (int i = 0; i < 192; i++) {
                double a0 = i * Math.PI * 2 / 192;
                double a1 = (i + 1) * Math.PI * 2 / 192;
                vertex(mesh, width / 2f, height / 2f, r0, a0, scopeColor(r0 / size));
                vertex(mesh, width / 2f, height / 2f, r1, a0, scopeColor(r1 / size));
                vertex(mesh, width / 2f, height / 2f, r1, a1, scopeColor(r1 / size));
                vertex(mesh, width / 2f, height / 2f, r0, a1, scopeColor(r0 / size));
            }
        }
        mesh.submit();
        graphics.horizontalLine(0, width, height / 2, 0xFF000000);
        graphics.verticalLine(width / 2, 0, height, 0xFF000000);
    }

    private static int scopeColor(float distance) {
        float t = Math.clamp((distance - 0.435f) / 0.025f, 0, 1);
        float mask = t * t * (3 - 2 * t);
        float haze = (0.12f + 0.03f * Math.clamp(distance / 0.46f, 0, 1)) * (1 - mask);
        float alpha = mask + haze;
        float brightness = haze / Math.max(alpha, 0.00001f);
        return ARGB.colorFromFloat(alpha, 0.96f * brightness, 0.97f * brightness, brightness);
    }

}

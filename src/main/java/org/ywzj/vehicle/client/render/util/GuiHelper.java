package org.ywzj.vehicle.client.render.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.ywzj.vehicle.client.shader.ModShaders;

public class GuiHelper {

    public static void drawCircle(PoseStack poseStack, float x, float y, float radius, int color, float thickness, float progress) {
        // Backwards-compatible wrapper: treat progress as end, start at 0
        drawCircle(poseStack, x, y, radius, color, thickness, 0.0f, progress);
    }

    public static void drawCircle(PoseStack poseStack, float x, float y, float radius, int color, float thickness, float start, float end) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        ShaderInstance shader = ModShaders.getCircleShader();
        if (shader == null) return; // Shader 尚未加载
        RenderSystem.setShader(() -> shader);

        BufferBuilder bufferbuilder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, ModShaders.HUD_CIRCLE);

        Matrix4f matrix = poseStack.last().pose();

        float alpha = (float)(color >> 24 & 255) / 255.0F;
        float red = (float)(color >> 16 & 255) / 255.0F;
        float green = (float)(color >> 8 & 255) / 255.0F;
        float blue = (float)(color & 255) / 255.0F;

        RenderSystem.depthMask(false);
        drawCircle(
                matrix, bufferbuilder,
                x, y,
                radius,
                red, green, blue, alpha,
                thickness, start, end
        );
        BufferUploader.drawWithShader(bufferbuilder.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    public static void drawCircle(
            Matrix4f matrix, BufferBuilder buf,
            float cx, float cy, float radius,
            float r, float g, float b, float a,
            float thickness, float start, float end
    ) {
        int fullBright = LightTexture.FULL_BRIGHT;
        buf.addVertex(matrix, cx - radius, cy + radius, 0)
                .setColor(r, g, b, a)
                .setUv(0, 1)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(thickness, start, end);
        buf.addVertex(matrix, cx + radius, cy + radius, 0)
                .setColor(r, g, b, a)
                .setUv(1, 1)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(thickness, start, end);
        buf.addVertex(matrix, cx + radius, cy - radius, 0)
                .setColor(r, g, b, a)
                .setUv(1, 0)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(thickness, start, end);
        buf.addVertex(matrix, cx - radius, cy - radius, 0)
                .setColor(r, g, b, a)
                .setUv(0, 0)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(thickness, start, end);
    }

    /**
     * 截断字符串至最大像素宽度，超出加省略号
     */
    public static String truncateText(Font font, String text, int maxPx) {
        if (font.width(text) <= maxPx) return text;
        String ellipsis = "..";
        int ellW = font.width(ellipsis);
        while (text.length() > 0 && font.width(text) + ellW > maxPx) {
            text = text.substring(0, text.length() - 1);
        }
        return text + ellipsis;
    }

    /**
     * 绘制扇形弧（用于进度圈）。
     * startFrac / endFrac ∈ [0, 1]，从 12 点方向顺时针。
     */
    public static void drawArc(GuiGraphics gg, float cx, float cy, float radius, float thickness,
                               float startFrac, float endFrac, int color) {
        if (endFrac <= startFrac) return;

        float a = ((color >> 24) & 255) / 255f;
        float r = ((color >> 16) & 255) / 255f;
        float g = ((color >>  8) & 255) / 255f;
        float b = ((color      ) & 255) / 255f;

        float inner = Math.max(0, radius - thickness);
        int segs = Math.max(8, (int) Math.ceil(192 * (endFrac - startFrac)));
        Matrix4f matrix = gg.pose().last().pose();
        float screenScale = (float) (Math.hypot(matrix.m00(), matrix.m01())
                * Minecraft.getInstance().getWindow().getGuiScale());
        float feather = Math.min((radius - inner) * 0.5f, 0.5f / Math.max(0.001f, screenScale));
        float[] radii = {radius, radius - feather, inner + feather, inner};
        float[] alphas = {0, a, a, 0};

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < segs; i++) {
            double angle0 = (startFrac + (endFrac - startFrac) * i / segs) * 2 * Math.PI - Math.PI / 2;
            double angle1 = (startFrac + (endFrac - startFrac) * (i + 1) / segs) * 2 * Math.PI - Math.PI / 2;
            float cos0 = (float) Math.cos(angle0);
            float sin0 = (float) Math.sin(angle0);
            float cos1 = (float) Math.cos(angle1);
            float sin1 = (float) Math.sin(angle1);
            for (int band = 0; band < radii.length - 1; band++) {
                float outer = radii[band];
                float inset = radii[band + 1];
                buf.addVertex(matrix, cx + cos0 * outer, cy + sin0 * outer, 0)
                        .setColor(r, g, b, alphas[band]);
                buf.addVertex(matrix, cx + cos0 * inset, cy + sin0 * inset, 0)
                        .setColor(r, g, b, alphas[band + 1]);
                buf.addVertex(matrix, cx + cos1 * inset, cy + sin1 * inset, 0)
                        .setColor(r, g, b, alphas[band + 1]);
                buf.addVertex(matrix, cx + cos1 * outer, cy + sin1 * outer, 0)
                        .setColor(r, g, b, alphas[band]);
            }
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }

    public static void drawOpticalScope(GuiGraphics guiGraphics, int width, int height, ResourceLocation texture, float scale) {
        ShaderInstance shader = texture == null
                ? ModShaders.getOpticalScopeShader()
                : ModShaders.getCustomScopeShader();
        if (shader == null || width <= 0 || height <= 0) {
            return;
        }
        guiGraphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> shader);
        if (texture != null) {
            RenderSystem.setShaderTexture(0, texture);
            shader.safeGetUniform("SightScale").set(scale);
        }
        shader.safeGetUniform("ScreenSize").set((float) width, (float) height);
        try {
            Matrix4f matrix = guiGraphics.pose().last().pose();
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(matrix, 0, height, 0).setUv(0, 1);
            buffer.addVertex(matrix, width, height, 0).setUv(1, 1);
            buffer.addVertex(matrix, width, 0, 0).setUv(1, 0);
            buffer.addVertex(matrix, 0, 0, 0).setUv(0, 0);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
    }

}

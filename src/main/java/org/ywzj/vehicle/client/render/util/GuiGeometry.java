package org.ywzj.vehicle.client.render.util;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.util.ARGB;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.List;

public class GuiGeometry implements VertexConsumer {

    private final GuiGraphicsExtractor graphics;
    private final Matrix3x2f pose;
    private final Mode mode;
    private final List<Vertex> vertices = new ArrayList<>();

    public GuiGeometry(GuiGraphicsExtractor graphics, Mode mode) {
        this.graphics = graphics;
        this.pose = new Matrix3x2f(graphics.pose());
        this.mode = mode;
    }

    public enum Mode { QUADS, TRIANGLES, TRIANGLE_FAN, TRIANGLE_STRIP }

    @Override
    public GuiGeometry addVertex(float x, float y, float z) {
        vertices.add(new Vertex(x, y, -1));
        return this;
    }

    @Override
    public GuiGeometry setColor(int red, int green, int blue, int alpha) {
        return setColor(ARGB.color(alpha, red, green, blue));
    }

    @Override
    public GuiGeometry setColor(int color) {
        Vertex vertex = vertices.getLast();
        vertices.set(vertices.size() - 1, new Vertex(vertex.x, vertex.y, color));
        return this;
    }

    @Override
    public GuiGeometry setUv(float u, float v) { return this; }

    @Override
    public GuiGeometry setUv1(int u, int v) { return this; }

    @Override
    public GuiGeometry setUv2(int u, int v) { return this; }

    @Override
    public GuiGeometry setUv3(float u, float v) { return this; }

    @Override
    public GuiGeometry setNormal(float x, float y, float z) { return this; }

    @Override
    public GuiGeometry setLineWidth(float width) { return this; }

    public void submit() {
        if (vertices.isEmpty()) {
            return;
        }
        List<Vertex> quads = new ArrayList<>();
        switch (mode) {
            case QUADS -> quads.addAll(vertices);
            case TRIANGLES -> {
                for (int i = 0; i + 2 < vertices.size(); i += 3) {
                    triangle(quads, vertices.get(i), vertices.get(i + 1), vertices.get(i + 2));
                }
            }
            case TRIANGLE_FAN -> {
                for (int i = 1; i + 1 < vertices.size(); i++) {
                    triangle(quads, vertices.getFirst(), vertices.get(i), vertices.get(i + 1));
                }
            }
            case TRIANGLE_STRIP -> {
                for (int i = 0; i + 2 < vertices.size(); i++) {
                    triangle(quads, vertices.get(i), vertices.get(i + 1), vertices.get(i + 2));
                }
            }
        }
        if (quads.isEmpty()) {
            return;
        }
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (Vertex vertex : quads) {
            minX = Math.min(minX, vertex.x);
            minY = Math.min(minY, vertex.y);
            maxX = Math.max(maxX, vertex.x);
            maxY = Math.max(maxY, vertex.y);
        }
        ScreenRectangle bounds = new ScreenRectangle((int) Math.floor(minX), (int) Math.floor(minY),
                (int) Math.ceil(maxX) - (int) Math.floor(minX), (int) Math.ceil(maxY) - (int) Math.floor(minY)).transformMaxBounds(pose);
        ScreenRectangle scissor = graphics.peekScissorStack();
        if (scissor != null) {
            bounds = bounds.intersection(scissor);
        }
        // 顶点、变换和裁剪范围均复制到状态中，避免提交阶段读取可变的 GUI 数据。
        graphics.submitGuiElementRenderState(new State(pose, List.copyOf(quads), scissor, bounds));
    }

    private static void triangle(List<Vertex> vertices, Vertex first, Vertex second, Vertex third) {
        vertices.add(first);
        vertices.add(second);
        vertices.add(third);
        vertices.add(third);
    }

    private record Vertex(float x, float y, int color) {}

    private record State(Matrix3x2fc pose, List<Vertex> vertices, ScreenRectangle scissorArea,
                         ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer buffer) {
            for (Vertex vertex : vertices) {
                buffer.addVertexWith2DPose(pose, vertex.x, vertex.y).setColor(vertex.color);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

    }

}

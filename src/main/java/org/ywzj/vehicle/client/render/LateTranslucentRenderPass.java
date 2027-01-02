package org.ywzj.vehicle.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.ywzj.vehicle.compat.TranslucentRenderCompat;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Mod.EventBusSubscriber(value = Dist.CLIENT)
public final class LateTranslucentRenderPass {

    private static final BufferBuilder BUFFER = new BufferBuilder(8192);
    private static final MultiBufferSource SOURCE = LateTranslucentRenderPass::getBuffer;
    private static final List<Batch> BATCHES = new ArrayList<>();
    private static byte[] triangleData = new byte[0];
    private static RenderType currentType;
    private static boolean collecting;
    private static RenderLevelStageEvent.Stage drawStage;

    private record Batch(RenderType type, BufferBuilder.RenderedBuffer buffer, float nearestZ) {

        private static final Comparator<Batch> BACK_TO_FRONT = Comparator.comparingDouble(Batch::nearestZ);

        private static float findNearestZ(BufferBuilder.RenderedBuffer buffer) {
            ByteBuffer vertices = buffer.vertexBuffer();
            int stride = buffer.drawState().format().getVertexSize();
            float nearest = Float.NEGATIVE_INFINITY;
            for (int offset = 2 * Float.BYTES; offset < vertices.limit(); offset += stride) {
                nearest = Math.max(nearest, vertices.getFloat(offset));
            }
            return Math.min(nearest, 0);
        }

        private void draw() {
            type.setupRenderState();
            try {
                BufferUploader.drawWithShader(buffer);
            } finally {
                type.clearRenderState();
            }
        }

    }

    public static MultiBufferSource getBufferSource(MultiBufferSource fallback) {
        return collecting ? SOURCE : fallback;
    }

    private static VertexConsumer getBuffer(RenderType type) {
        if (currentType != type) {
            finishBatch();
            BUFFER.begin(type.mode(), type.format());
            currentType = type;
        }
        return BUFFER;
    }

    private static void finishBatch() {
        if (currentType == null) {
            return;
        }
        if (currentType.mode() == VertexFormat.Mode.QUADS && !BUFFER.isCurrentBatchEmpty()) {
            BUFFER.setQuadSorting(RenderSystem.getVertexSorting());
        }
        var buffer = BUFFER.endOrDiscardIfEmpty();
        if (buffer != null) {
            if (currentType.mode() == VertexFormat.Mode.TRIANGLES) {
                sortTriangles(buffer);
            }
            BATCHES.add(new Batch(currentType, buffer, Batch.findNearestZ(buffer)));
        }
        currentType = null;
    }

    // 原版只支持四边形排序，网格按三角形重心使用相同的排序规则
    private static void sortTriangles(BufferBuilder.RenderedBuffer buffer) {
        int count = buffer.drawState().vertexCount() / 3;
        if (count < 2) {
            return;
        }
        ByteBuffer vertices = buffer.vertexBuffer();
        int stride = buffer.drawState().format().getVertexSize();
        int triangleSize = stride * 3;
        Vector3f[] centers = new Vector3f[count];
        Vector3f vertex = new Vector3f();
        for (int i = 0; i < count; i++) {
            int offset = i * triangleSize;
            centers[i] = new Vector3f(offset, vertices)
                    .add(vertex.set(offset + stride, vertices))
                    .add(vertex.set(offset + stride * 2, vertices))
                    .div(3.0F);
        }

        // 复用暂存区，整组三个顶点搬移，保留绕序和所有顶点属性
        if (triangleData.length < vertices.remaining()) {
            triangleData = new byte[vertices.remaining()];
        }
        vertices.get(0, triangleData, 0, vertices.remaining());
        for (int index : RenderSystem.getVertexSorting().sort(centers)) {
            vertices.put(triangleData, index * triangleSize, triangleSize);
        }
    }

    private static void clear() {
        if (BUFFER.building()) {
            BUFFER.end().release();
        }
        collecting = false;
        drawStage = null;
        currentType = null;
        BUFFER.discard();
        BATCHES.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            clear();
            collecting = true;
            drawStage = TranslucentRenderCompat.drawStage();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            collecting = false;
            finishBatch();
        } else if (event.getStage() == drawStage && !BATCHES.isEmpty()) {
            boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            try {
                RenderSystem.depthMask(true);
                BATCHES.sort(Batch.BACK_TO_FRONT);
                BATCHES.forEach(Batch::draw);
            } finally {
                RenderSystem.depthMask(depthMask);
                clear();
            }
        }
    }

}

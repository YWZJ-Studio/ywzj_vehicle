package org.ywzj.vehicle.client.render;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.mesh.render.MeshSubmissionContext;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class RenderScene implements GeometryBufferSource {

    private static final ThreadLocal<Integer> LIGHT_OVERRIDE = new ThreadLocal<>();

    public static int light(int fallback) {
        Integer light = LIGHT_OVERRIDE.get();
        return light == null ? fallback : light;
    }

    public static EntityRenderState entityState(Entity entity, float partialTick, int light) {
        Integer previous = LIGHT_OVERRIDE.get();
        LIGHT_OVERRIDE.set(light);
        try {
            var state = Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(entity, partialTick);
            state.lightCoords = light;
            state.shadowPieces.clear();
            state.nameTag = null;
            return state;
        } finally {
            if (previous == null) LIGHT_OVERRIDE.remove();
            else LIGHT_OVERRIDE.set(previous);
        }
    }

    private static final BlockDisplayContext BLOCK_CONTEXT = BlockDisplayContext.create();
    private GeometryBufferSource buffers;
    private GeometryFrame geometry;
    private final List<BiConsumer<PoseStack, SubmitNodeCollector>> submissions = new ArrayList<>();

    public static RenderScene extract(Consumer<GeometryBufferSource> renderer) {
        RenderScene scene = new RenderScene();
        scene.geometry = GeometryFrame.extract(buffers -> {
            scene.buffers = buffers;
            renderer.accept(scene);
        });
        scene.buffers = null;
        return scene;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return buffers.getBuffer(type);
    }

    public void submit(PoseStack pose, SubmitNodeCollector collector) {
        geometry.submit(pose, collector);
        for (var submission : submissions) {
            submission.accept(pose, collector);
        }
    }

    private static void capture(GeometryBufferSource buffers, PoseStack pose, BiConsumer<PoseStack, SubmitNodeCollector> submission) {
        if (buffers instanceof RenderScene scene) {
            Matrix4f transform = new Matrix4f(pose.last().pose());
            scene.submissions.add((parent, collector) -> {
                parent.pushPose();
                parent.mulPose(transform);
                submission.accept(parent, collector);
                parent.popPose();
            });
        } else {
            // SBM 的物品提交阶段已提供收集器，直接提交提取后的原版模型状态。
            submission.accept(pose, MeshSubmissionContext.current());
        }
    }

    public static void textBackground(PoseStack pose, GeometryBufferSource buffers, float x0, float y0, float x1, float y1, int color, int light) {
        capture(buffers, pose, (stack, collector) -> collector.submitTextBackground(stack, x0, y0, x1, y1, color, DisplayMode.NORMAL, light));
    }

    public static void text(PoseStack pose, GeometryBufferSource buffers, Component text, int color, int light) {
        var sequence = text.getVisualOrderText();
        capture(buffers, pose, (stack, collector) -> collector.submitText(stack, 0, 0, sequence, false, DisplayMode.NORMAL, light, color, 0, 0));
    }

    public static void entity(PoseStack pose, GeometryBufferSource buffers, Entity entity, float partialTick, int light) {
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        var state = entityState(entity, partialTick, light);
        state.lightCoords = light;
        state.shadowPieces.clear();
        state.nameTag = null;
        capture(buffers, pose, (stack, collector) -> dispatcher.submit(state, new CameraRenderState(), 0, 0, 0, stack, collector));
    }

    public static void block(PoseStack pose, GeometryBufferSource buffers, BlockState block, int light, int overlay) {
        BlockModelRenderState state = new BlockModelRenderState();
        Minecraft.getInstance().getBlockModelResolver().update(state, block, BLOCK_CONTEXT);
        capture(buffers, pose, (stack, collector) -> state.submitMultiLayer(stack, collector, light, overlay, 0));
    }

    public static void item(PoseStack pose, GeometryBufferSource buffers, ItemStack item, ItemDisplayContext context, Entity owner, int light, int overlay) {
        ItemStackRenderState state = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForNonLiving(state, item, context, owner);
        capture(buffers, pose, (stack, collector) -> state.submit(stack, collector, light, overlay, 0));
    }

}

package org.ywzj.vehicle.client.render.entity.block;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.client.render.RenderScene;

public abstract class ModelBlockEntityRenderer<T extends BlockEntity> implements BlockEntityRenderer<T, ModelBlockEntityRenderer.State> {

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(T entity, State state, float partialTick, Vec3 cameraPosition, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, cameraPosition, breakProgress);
        // 方块实体和模型姿态只在提取阶段访问。
        state.geometry = RenderScene.extract(buffers -> render(entity, partialTick, new PoseStack(), buffers,
                state.lightCoords, OverlayTexture.NO_OVERLAY));
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.geometry != null) {
            state.geometry.submit(poseStack, collector);
        }
    }

    public abstract void render(T entity, float partialTick, PoseStack poseStack, GeometryBufferSource buffers, int light, int overlay);

    public static class State extends BlockEntityRenderState {
        public RenderScene geometry;
    }

}

package org.ywzj.vehicle.client.render.entity;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.ywzj.vehicle.client.render.RenderScene;

public abstract class ModelEntityRenderer<T extends Entity> extends EntityRenderer<T, ModelEntityRenderer.State> {

    protected ModelEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(T entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        // 手办盒和界面预览实体未加入世界，26.3 在未分配 ID 时调用 getId() 会抛出异常。
        state.entityId = entity.isAddedToLevel() ? entity.getId() : 0;
        state.entityUuid = entity.getUUID();
        state.lightCoords = RenderScene.light(state.lightCoords);
        // 在提取阶段读取实体和动画，提交阶段只使用不可变的几何快照。
        state.geometry = RenderScene.extract(buffers -> render(entity, entity.getYRot(), partialTick,
                new PoseStack(), buffers, state.lightCoords));
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        if (state.geometry != null) {
            state.geometry.submit(poseStack, collector);
        }
    }

    public void render(T entity, float yaw, float partialTick, PoseStack poseStack, GeometryBufferSource buffers, int light) {}

    public abstract Identifier getTextureLocation(T entity);

    public static class State extends EntityRenderState {
        public RenderScene geometry;
        public int entityId;
        public java.util.UUID entityUuid;
    }

}

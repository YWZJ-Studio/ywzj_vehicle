package org.ywzj.vehicle.client.render.util;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.render.RenderScene;

import java.util.function.BiConsumer;

@EventBusSubscriber(modid = YwzjVehicle.MOD_ID, value = Dist.CLIENT)
public class GuiModelPreview extends PictureInPictureRenderer<GuiModelPreview.State> {

    private final Projection previewProjection = new Projection();
    private final ProjectionMatrixBuffer previewProjectionBuffer = new ProjectionMatrixBuffer("Vehicle preview");

    /** 模型以 Z=0 为中心；GUI 前后顺序由 PIP 提交顺序决定，不再使用旧版的 Z=512。 */
    public static void render(GuiGraphicsExtractor graphics, BiConsumer<PoseStack, GeometryBufferSource> renderer) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        PoseStack pose = new PoseStack();
        var guiPose = graphics.pose();
        pose.mulPose(new Matrix4f().m00(guiPose.m00()).m01(guiPose.m01())
                .m10(guiPose.m10()).m11(guiPose.m11()).m30(guiPose.m20()).m31(guiPose.m21()));
        RenderScene scene = RenderScene.extract(buffers -> renderer.accept(pose, buffers));
        // 预览中的三维变换独立于 GUI 二维栈，最终由画中画纹理统一参与裁剪和排序。
        graphics.submitPictureInPictureRenderState(new State(scene, width, height,
                new Matrix3x2f(), graphics.peekScissorStack()));
    }

    @SubscribeEvent
    public static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(State.class, GuiModelPreview::new);
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    public void prepare(State state, GuiRenderState guiRenderState, FeatureRenderDispatcher dispatcher, int guiScale) {
        configureProjection(previewProjection, state.x1 * guiScale, state.y1 * guiScale);
        super.prepare(state, guiRenderState, dispatcher, guiScale);
    }

    static void configureProjection(Projection projection, int width, int height) {
        // 原版 PIP 固定在 ±1000；模型深度同 XY 一样乘 GUI 缩放。
        // 按物理视口设置深度，容纳各预览界面最高 10 倍的模型缩放。
        float depth = Math.max(1000.0F, Math.max(width, height) * 32.0F);
        projection.setupOrtho(-depth, depth, width, height, true);
    }

    @Override
    protected void renderToTexture(State state, PoseStack poseStack, SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        // 基类 prepare 会先安装自己的投影，必须在提交模型前覆盖其深度范围。
        RenderSystem.setProjectionMatrix(previewProjectionBuffer.getBuffer(previewProjection), ProjectionType.ORTHOGRAPHIC);
        poseStack.scale(1, 1, -1);
        poseStack.translate(-state.x1 / 2f, -state.y1, 0);
        state.scene.submit(poseStack, collector);
    }

    @Override
    protected String getTextureLabel() {
        return "ywzj_vehicle_preview";
    }

    @Override
    public void close() {
        try {
            super.close();
        } finally {
            previewProjectionBuffer.close();
        }
    }

    public record State(RenderScene scene, int x1, int y1, Matrix3x2fc pose, ScreenRectangle scissorArea)
            implements PictureInPictureRenderState {
        @Override
        public int x0() { return 0; }
        @Override
        public int y0() { return 0; }
        @Override
        public float scale() { return 1; }
        @Override
        public ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(0, 0, x1, y1, pose, scissorArea);
        }
    }

}

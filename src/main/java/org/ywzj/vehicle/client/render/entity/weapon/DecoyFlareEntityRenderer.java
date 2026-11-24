package org.ywzj.vehicle.client.render.entity.weapon;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import org.ywzj.vehicle.client.render.entity.ModelEntityRenderer;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.entity.weapon.DecoyFlareEntity;

public class DecoyFlareEntityRenderer extends ModelEntityRenderer<DecoyFlareEntity> {

    public DecoyFlareEntityRenderer(EntityRendererProvider.Context pContext) {
        super(pContext);
    }

    @Override
    public boolean shouldRender(DecoyFlareEntity pLivingEntity, Frustum pCamera, double pCamX, double pCamY, double pCamZ, float partialTick) {
        return true;
    }

    @Override
    public void render(
            DecoyFlareEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            GeometryBufferSource bufferSource,
            int packedLight
    ) {
        poseStack.pushPose();
        poseStack.translate(0.0, 0.1, 0.0);
        poseStack.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        float age = entity.tickCount + partialTick;
        float scale = 0.9f + (float) Math.sin(age * 0.5f) * 0.1f;
        poseStack.scale(scale, scale, scale);
        VertexConsumer buffer = bufferSource.getBuffer(RenderTypes.entityTranslucentEmissive(getTextureLocation(entity)));
        PoseStack.Pose pose = poseStack.last();
        int fullBright = LightCoordsUtil.FULL_BRIGHT;
        float r = 1.0f;
        float g = 1.0f;
        float b = 1.0f;
        float a = 1.0f;
        buffer.addVertex(pose.pose(), -0.5f, -0.5f, 0.0f)
                .setColor(r, g, b, a)
                .setUv(0.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(pose, 0, 0, -1);
        buffer.addVertex(pose.pose(), -0.5f, 0.5f, 0.0f)
                .setColor(r, g, b, a)
                .setUv(0.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(pose, 0, 0, -1);
        buffer.addVertex(pose.pose(), 0.5f, 0.5f, 0.0f)
                .setColor(r, g, b, a)
                .setUv(1.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(pose, 0, 0, -1);
        buffer.addVertex(pose.pose(), 0.5f, -0.5f, 0.0f)
                .setColor(r, g, b, a)
                .setUv(1.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setUv2(fullBright & 0xFFFF, fullBright >> 16 & 0xFFFF)
                .setNormal(pose, 0, 0, -1);
        poseStack.popPose();
    }

    @Override
    public Identifier getTextureLocation(DecoyFlareEntity pEntity) {
        return InternalAssets.DECOY_FLARE_TEXTURE;
    }

}

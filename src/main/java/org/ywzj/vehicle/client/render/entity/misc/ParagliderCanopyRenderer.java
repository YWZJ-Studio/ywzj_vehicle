package org.ywzj.vehicle.client.render.entity.misc;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.resource.BedrockModelResources;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.client.render.entity.ModelEntityRenderer;
import org.ywzj.vehicle.entity.misc.ParagliderCanopy;
import org.ywzj.vehicle.resource.ParachuteModels;

public class ParagliderCanopyRenderer extends ModelEntityRenderer<ParagliderCanopy> {

    private BakedModelInstance modelInstance;

    public ParagliderCanopyRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ParagliderCanopy entity, float entityYaw, float partialTick, PoseStack poseStack, GeometryBufferSource bufferSource, int packedLight) {
        if (modelInstance == null) {
            BakedBedrockModel model = BedrockModelResources.getInstance().getBakedModel(ParachuteModels.PARAGLIDER_CANOPY);
            if (model == null) {
                return;
            }
            modelInstance = model.createInstance();
        }
        poseStack.pushPose();
        {
            float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
            Entity owner = entity.getOwner();
            if (!entity.isFalling() && owner != null) {
                Vec3 ownerPosition = owner.getPosition(partialTick);
                Vec3 canopyPosition = entity.getPosition(partialTick);
                poseStack.translate(
                        ownerPosition.x - canopyPosition.x,
                        ownerPosition.y - canopyPosition.y - 0.1f,
                        ownerPosition.z - canopyPosition.z
                );
                yaw = owner instanceof LivingEntity livingEntity
                        ? Mth.rotLerp(partialTick, livingEntity.yBodyRotO, livingEntity.yBodyRot)
                        : Mth.rotLerp(partialTick, owner.yRotO, owner.getYRot());
            }
            poseStack.rotate(Axis.YP.rotationDegrees(180.0F - yaw));
            modelInstance.renderToBuffer(
                    poseStack,
                    bufferSource,
                    RenderTypes.entityCutout(ParachuteModels.PARAGLIDER_CANOPY_TEXTURE),
                    BedrockModelRenderTypes.polyMeshCutout(ParachuteModels.PARAGLIDER_CANOPY_TEXTURE),
                    packedLight,
                    OverlayTexture.NO_OVERLAY
            );
        }
        poseStack.popPose();
    }

    @Override
    public Identifier getTextureLocation(ParagliderCanopy entity) {
        return ParachuteModels.PARAGLIDER_CANOPY_TEXTURE;
    }

}

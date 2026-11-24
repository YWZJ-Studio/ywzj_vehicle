package org.ywzj.vehicle.client.render.item;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.item.MachineMaxBlockItem;
import org.ywzj.vehicle.resource.BedrockModelLoader;

import javax.annotation.Nonnull;

public class MachineMaxBlockItemRenderer extends ModelItemRenderer {

    public MachineMaxBlockItemRenderer(BlockEntityRenderDispatcher pBlockEntityRenderDispatcher, EntityModelSet pEntityModelSet) {
        super(pBlockEntityRenderDispatcher, pEntityModelSet);
    }

    @Override
    public void renderByItem(@Nonnull ItemStack itemStack, @Nonnull ItemDisplayContext transformType, @Nonnull PoseStack poseStack, @Nonnull GeometryBufferSource bufferSource, int pPackedLight, int pPackedOverlay) {
        if (itemStack.getItem() instanceof MachineMaxBlockItem) {
            BedrockModel machineMaxBlockModel = BedrockModelLoader.getModel(InternalAssets.MACHINE_MAX_BLOCK_MODEL);
            poseStack.pushPose();
            {
                if (transformType == ItemDisplayContext.FIXED) {
                    poseStack.translate(0.5, 0.15f, 0.5);
                    poseStack.scale(0.7F, 0.7F, 0.7F);
                } else if (transformType == ItemDisplayContext.GUI) {
                    poseStack.translate(0.5f, 0.15f, 0.5f);
                    poseStack.rotate(Axis.XP.rotationDegrees(20));
                    poseStack.rotate(Axis.YP.rotationDegrees(165));
                    poseStack.scale(0.7F, 0.7F, 0.7F);
                } else {
                    poseStack.translate(0.5, 0.3f, 0.5);
                    poseStack.scale(0.5f, 0.5f, 0.5f);
                }
                machineMaxBlockModel.renderToBuffer(poseStack, bufferSource,
                        RenderTypes.entityCutout(InternalAssets.MACHINE_MAX_BLOCK_TEXTURE),
                        BedrockModelRenderTypes.polyMeshCutout(InternalAssets.MACHINE_MAX_BLOCK_TEXTURE),
                        pPackedLight,
                        OverlayTexture.pack(0f, false)
                );
            }
            poseStack.popPose();
        }
    }

}

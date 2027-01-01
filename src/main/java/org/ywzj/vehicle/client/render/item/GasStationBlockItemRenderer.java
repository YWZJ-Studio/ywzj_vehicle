package org.ywzj.vehicle.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.ywzj.vehicle.client.render.entity.block.GasStationBlockRenderer;

public class GasStationBlockItemRenderer extends BlockEntityWithoutLevelRenderer {

    public GasStationBlockItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {
        super(dispatcher, models);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        if (context == ItemDisplayContext.GUI) {
            poseStack.mulPose(Axis.XP.rotationDegrees(18));
            poseStack.mulPose(Axis.YP.rotationDegrees(150));
            poseStack.scale(0.43F, 0.43F, 0.43F);
        } else {
            poseStack.scale(0.4F, 0.4F, 0.4F);
        }
        poseStack.translate(0, -1, 0);
        GasStationBlockRenderer.renderModel(poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }

}

package org.ywzj.vehicle.client.render.entity.block;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.ywzj.vehicle.blockentity.FigureBoxBlockEntity;
import org.ywzj.vehicle.client.render.RenderScene;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

public class FigureBoxBlockRenderer extends ModelBlockEntityRenderer<FigureBoxBlockEntity> {

    public FigureBoxBlockRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(FigureBoxBlockEntity figureBoxBlockEntity, float partialTicks, PoseStack poseStack, GeometryBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        if (figureBoxBlockEntity.getEntity() == null) {
            return;
        }
        renderEntity(poseStack, figureBoxBlockEntity, bufferSource, packedLight);
    }

    public static void renderEntity(PoseStack poseStack, FigureBoxBlockEntity figureBoxBlockEntity, GeometryBufferSource bufferSource, int packedLight) {
        Entity entity = figureBoxBlockEntity.getEntity();
        if (entity == null) return;
        entity.snapTo(figureBoxBlockEntity.getBlockPos().getX() + 0.5,
                figureBoxBlockEntity.getBlockPos().getY(),
                figureBoxBlockEntity.getBlockPos().getZ() + 0.5,
                0, 0);
        poseStack.pushPose();
        {
            double length;
            if (entity instanceof AbstractVehicle vehicle) {
                length = vehicle.getStructureLength();
            } else {
                length = entity.getBbHeight() * 2;
            }
            poseStack.translate(0.5, 0.2, 0.5);
            float scale = (float) (1 / length / 1.2);
            scale *= figureBoxBlockEntity.scale;
            poseStack.translate(figureBoxBlockEntity.xShift, figureBoxBlockEntity.yShift, figureBoxBlockEntity.zShift);
            poseStack.scale(scale, scale, scale);
            poseStack.rotate(Axis.YP.rotationDegrees(figureBoxBlockEntity.yRot));
            poseStack.rotate(Axis.XP.rotationDegrees(figureBoxBlockEntity.xRot));
            poseStack.rotate(Axis.ZP.rotationDegrees(figureBoxBlockEntity.zRot));
            EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            if (entity instanceof ItemEntity itemEntity) {
                ItemStack itemStack = itemEntity.getItem();
                RenderScene.item(poseStack, bufferSource, itemStack, ItemDisplayContext.GROUND, entity, packedLight, OverlayTexture.NO_OVERLAY);
            } else {
                RenderScene.entity(poseStack, bufferSource, entity, 0, packedLight);
            }
        }
        poseStack.popPose();
    }

}

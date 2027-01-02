package org.ywzj.vehicle.client.render.entity.block;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.block.GasStationBlock;
import org.ywzj.vehicle.blockentity.GasStationBlockEntity;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.resource.BedrockModelLoader;

public class GasStationBlockRenderer implements BlockEntityRenderer<GasStationBlockEntity> {

    private final Font font;

    public GasStationBlockRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public boolean shouldRender(GasStationBlockEntity blockEntity, Vec3 cameraPos) {
        return true;
    }

    @Override
    public void render(GasStationBlockEntity station, float partialTicks, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Direction facing = station.getBlockState().getValue(GasStationBlock.FACING);
        poseStack.pushPose();
        poseStack.translate(0.5, 0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        renderModel(poseStack, bufferSource, packedLight, packedOverlay);

        Component text = Items.COAL.getDescription().copy().append(" x " + station.getCoalCount());
        int width = font.width(text);
        float scale = Math.min(0.018F, 9F / (16 * width));
        poseStack.translate(1F / 16, 23.25F / 16, -5.32F / 16);
        poseStack.mulPose(Axis.YP.rotationDegrees(180));
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(text, -width / 2F, -font.lineHeight / 2F, 0xFFB3CF81,
                false, poseStack.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    public static void renderModel(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BedrockModel model = BedrockModelLoader.getModel(InternalAssets.GAS_STATION_BLOCK_MODEL);
        model.renderToBuffer(poseStack, bufferSource,
                RenderType.entityCutout(InternalAssets.GAS_STATION_BLOCK_TEXTURE),
                BedrockModelRenderTypes.polyMeshCutout(InternalAssets.GAS_STATION_BLOCK_TEXTURE),
                packedLight, packedOverlay);
    }

}

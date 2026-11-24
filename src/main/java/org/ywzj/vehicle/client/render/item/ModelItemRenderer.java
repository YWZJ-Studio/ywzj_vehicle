package org.ywzj.vehicle.client.render.item;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.IFPGeoItemRenderer;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public abstract class ModelItemRenderer implements IFPGeoItemRenderer {

    protected ModelItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {}

    @Override
    public void renderFirstPerson(LocalPlayer player, ItemStack stack, ItemDisplayContext context,
                                  PoseStack poseStack, GeometryBufferSource buffers, int light, float partialTick) {
        renderByItem(stack, context, poseStack, buffers, light, OverlayTexture.NO_OVERLAY);
    }

}

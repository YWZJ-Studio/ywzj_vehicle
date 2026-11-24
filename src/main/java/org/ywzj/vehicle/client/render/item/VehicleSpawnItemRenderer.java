package org.ywzj.vehicle.client.render.item;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.model.SlotModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.joml.Matrix4f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.render.RenderScene;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.custom.CommonAssetsManager;
import org.ywzj.vehicle.item.VehicleSpawnItem;

import javax.annotation.Nonnull;

import static org.ywzj.vehicle.api.entity.ICustomVehicle.TAG_VEHICLE_ID;

public class VehicleSpawnItemRenderer extends ModelItemRenderer {

    private static final SlotModel VEHICLE_SPAWN_ITEM_MODEL = new SlotModel();

    public VehicleSpawnItemRenderer(BlockEntityRenderDispatcher pBlockEntityRenderDispatcher, EntityModelSet pEntityModelSet) {
        super(pBlockEntityRenderDispatcher, pEntityModelSet);
    }

    @Override
    public void renderByItem(@Nonnull ItemStack itemStack, @Nonnull ItemDisplayContext transformType, @Nonnull PoseStack poseStack, @Nonnull GeometryBufferSource pBuffer, int pPackedLight, int pPackedOverlay) {
        if (itemStack.getItem() instanceof VehicleSpawnItem) {
            CompoundTag tag = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            Identifier vehicleId = YwzjVehicle.resourceLocation(tag.getStringOr(TAG_VEHICLE_ID, ""));
            var display = ClientAssetsManager.INSTANCE.getVehicleDisplay(vehicleId).orElse(null);
            poseStack.pushPose();
            {
                poseStack.translate(0.5, 0.5, 0.5);
                if (transformType == ItemDisplayContext.FIXED) {
                    poseStack.rotate(Axis.YP.rotationDegrees(180.0F));
                    poseStack.translate(0.0D, 0.0D, -0.5D);
                }
                if (display != null) {
                    Identifier slotTexture = display.getSlotTexture();
                    if (slotTexture != null) {
                        if (transformType != ItemDisplayContext.GUI && transformType != ItemDisplayContext.FIXED) {
                            poseStack.rotate(Axis.YN.rotationDegrees(-45f));
                        }
                        renderExperimentalMark(transformType, vehicleId, poseStack, pBuffer, pPackedLight);
                        VertexConsumer buffer = pBuffer.getBuffer(RenderTypes.entityTranslucent(slotTexture));
                        VEHICLE_SPAWN_ITEM_MODEL.renderToBuffer(poseStack, buffer, pPackedLight, pPackedOverlay, 1, 1, 1, 1);
                        poseStack.popPose();
                        return;
                    }
                }
                VertexConsumer buffer = pBuffer.getBuffer(RenderTypes.entityTranslucent(MissingTextureAtlasSprite.getLocation()));
                VEHICLE_SPAWN_ITEM_MODEL.renderToBuffer(poseStack, buffer, pPackedLight, pPackedOverlay, 1, 1, 1, 1);
                renderExperimentalMark(transformType, vehicleId, poseStack, pBuffer, pPackedLight);
            }
            poseStack.popPose();
        }
    }

    private void renderExperimentalMark(@Nonnull ItemDisplayContext transformType, Identifier vehicleId, @Nonnull PoseStack poseStack, @Nonnull GeometryBufferSource pBuffer, int pPackedLight) {
        if (transformType != ItemDisplayContext.GUI) {
            return;
        }
        var vehicleData = CommonAssetsManager.vehicleDataManager().getVehicleData(vehicleId).orElse(null);
        if (vehicleData == null || !vehicleData.isExperimental()) {
            return;
        }
        RenderScene.textBackground(poseStack, pBuffer, -0.5f, -0.5f, 0.5f, 0.5f, 0x99404040, pPackedLight);
        var font = Minecraft.getInstance().font;
        Component text = Component.translatable("tips.experimental");
        poseStack.pushPose();
        {
            poseStack.translate(-0.45, 0.45f, 0);
            float scale = 0.03F;
            poseStack.scale(scale, -scale, scale);
            Matrix4f textMatrix = poseStack.last().pose();
            RenderScene.text(poseStack, pBuffer, text, 0xFFFF0000, pPackedLight);
        }
        poseStack.popPose();
    }

}

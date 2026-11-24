package org.ywzj.vehicle.client.render.item;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.model.SlotModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllBlocks;
import org.ywzj.vehicle.blockentity.FigureBoxBlockEntity;
import org.ywzj.vehicle.client.render.RenderScene;
import org.ywzj.vehicle.client.render.entity.block.FigureBoxBlockRenderer;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.item.FigureBoxItem;
import org.ywzj.vehicle.util.NbtUtil;

import javax.annotation.Nonnull;
import java.util.concurrent.TimeUnit;

public class FigureBoxItemRenderer extends ModelItemRenderer {

    private static final SlotModel VEHICLE_SLOT_MODEL = new SlotModel();
    private final FigureBoxBlockEntity figureBoxBlockEntity = new FigureBoxBlockEntity(BlockPos.ZERO, Blocks.AIR.defaultBlockState());
    private final LoadingCache<ItemStack, Entity> entityCache = CacheBuilder.newBuilder()
            .weakKeys()
            .maximumSize(50)
            .expireAfterAccess(60, TimeUnit.SECONDS)
            .build(new CacheLoader<>() {
                @Override
                public Entity load(ItemStack stack) {
                    CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                    String entityId = tag.getStringOr("entityId", "");
                    CompoundTag entityData = tag.getCompoundOrEmpty("entityData");
                    EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(YwzjVehicle.resourceLocation(entityId));
                    if (type != null) {
                        Entity entity = type.create(Minecraft.getInstance().level, EntitySpawnReason.LOAD);
                        if (entity != null) {
                            NbtUtil.loadEntity(entity, entityData);
                        }
                        if (entity instanceof AbstractVehicle vehicle) {
                            vehicle.initDisplayData();
                        }
                        return entity;
                    }
                    return null;
                }
            });

    public FigureBoxItemRenderer(BlockEntityRenderDispatcher pBlockEntityRenderDispatcher, EntityModelSet pEntityModelSet) {
        super(pBlockEntityRenderDispatcher, pEntityModelSet);
        figureBoxBlockEntity.yRot = -45;
    }

    @Override
    public void renderByItem(@Nonnull ItemStack itemStack, @Nonnull ItemDisplayContext transformType, @Nonnull PoseStack poseStack, @Nonnull GeometryBufferSource pBuffer, int pPackedLight, int pPackedOverlay) {
        if (itemStack.getItem() instanceof FigureBoxItem) {
            BlockState state = AllBlocks.FIGURE_BOX_BLOCK.get().defaultBlockState();
            poseStack.pushPose();
            {
                if (transformType == ItemDisplayContext.FIXED) {
                    poseStack.translate(0.5, 0.5, 0.5);
                    poseStack.scale(0.8f, 0.8f, 0.8f);
                    poseStack.translate(-0.5, -0.5, -0.5);
                } else if (transformType == ItemDisplayContext.GUI) {
                    poseStack.translate(0.5, 0.5, 0.5);
                    poseStack.rotate(Axis.XP.rotationDegrees(20));
                    poseStack.rotate(Axis.YP.rotationDegrees(-15));
                    poseStack.scale(0.8f, 0.8f, 0.8f);
                    poseStack.translate(-0.5, -0.5, -0.5);
                } else {
                    poseStack.translate(0.5, 0.5, 0.5);
                    poseStack.scale(0.5f, 0.5f, 0.5f);
                    poseStack.translate(-0.5, 0, -0.5);
                }
                RenderScene.block(poseStack, pBuffer, state, pPackedLight, pPackedOverlay);
                CompoundTag tag = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                if (tag.contains("entityId") && tag.contains("entityData")) {
                    try {
                        Entity entity = entityCache.getUnchecked(itemStack);
                        if (entity == null) {
                            poseStack.popPose();
                            return;
                        }
                        if (entity instanceof AbstractVehicle vehicle && transformType == ItemDisplayContext.GUI) {
                            Identifier vehicleId = vehicle.getVehicleId();
                            VehicleDisplay<?, ?> display = ClientAssetsManager.INSTANCE.getVehicleDisplay(vehicleId).orElse(null);
                            if (display != null) {
                                Identifier slotTexture = display.getSlotTexture();
                                if (slotTexture != null) {
                                    AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(slotTexture);
                                    if (texture != Minecraft.getInstance().getTextureManager().getTexture(MissingTextureAtlasSprite.getLocation())) {
                                        poseStack.translate(0.5, 0.6, 0);
                                        VertexConsumer buffer = pBuffer.getBuffer(RenderTypes.text(slotTexture));
                                        VEHICLE_SLOT_MODEL.renderToBuffer(poseStack, buffer, pPackedLight, pPackedOverlay, 1, 1, 1, 1);
                                        poseStack.popPose();
                                        return;
                                    }
                                }
                            }
                        }
                        figureBoxBlockEntity.setEntity(entity);
                        FigureBoxBlockRenderer.renderEntity(poseStack, figureBoxBlockEntity, pBuffer, pPackedLight);
                    } catch (Exception exception) {
                        exception.printStackTrace();
                    }
                }
            }
            poseStack.popPose();
        }
    }

}

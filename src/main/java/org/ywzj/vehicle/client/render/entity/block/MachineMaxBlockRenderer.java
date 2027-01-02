package org.ywzj.vehicle.client.render.entity.block;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockBone;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.TreeModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.tree.ICube;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.tree.TreeBoneDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.tree.TreeGeometryWriter;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.ywzj.vehicle.api.client.light.DynamicLight;
import org.ywzj.vehicle.block.MachineMaxBlock;
import org.ywzj.vehicle.blockentity.MachineMaxBlockEntity;
import org.ywzj.vehicle.blockentity.MachineMaxBlockEntity.PrintingLayout;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.client.shader.light.DynamicLightManager;
import org.ywzj.vehicle.recipe.VehiclePrintingIngredient;
import org.ywzj.vehicle.recipe.VehiclePrintingRecipe;
import org.ywzj.vehicle.resource.BedrockModelLoader;

import java.util.List;

public class MachineMaxBlockRenderer implements BlockEntityRenderer<MachineMaxBlockEntity> {

    private static final Component STANDBY = Component.translatable("screen.machine_max.status.standby");
    private static final Vec3 LAMP_COLOR = new Vec3(1, 0.8, 0.56);
    private static final float SCREEN_WIDTH = 140;
    private static final float SCREEN_HEIGHT = 77;
    private static final float PREVIEW_PITCH = 15 * Mth.DEG_TO_RAD;
    private static final int ROTATION_TICKS = 160;
    private final Font font;
    private final ItemRenderer itemRenderer;

    public MachineMaxBlockRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
        itemRenderer = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(MachineMaxBlockEntity blockEntity, Vec3 cameraPos) {
        return true;
    }

    @Override
    public void render(MachineMaxBlockEntity machineMaxBlockEntity, float partialTicks, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        poseStack.translate(0.5, 0, 0.5);
        float yRot;
        Direction facing = machineMaxBlockEntity.getBlockState().getValue(MachineMaxBlock.FACING);
        switch (facing) {
            case NORTH -> yRot = 0;
            case SOUTH -> yRot = 180f;
            case WEST -> yRot = 90f;
            case EAST -> yRot = 270f;
            default -> yRot = 0f;
        }
        poseStack.rotateAround(Axis.YP.rotationDegrees(yRot), 0, 0, 0);

        BedrockModel machineMaxBlockModel = BedrockModelLoader.getModel(InternalAssets.MACHINE_MAX_BLOCK_MODEL);
        BedrockBone lamps = machineMaxBlockModel.getBone("illum_lamps");
        if (lamps != null) {
            lamps.illuminated = true;
            // 光源贴着灯管下沿，光面向内收拢以照到侧壁
            Vec3 center = Vec3.atBottomCenterOf(machineMaxBlockEntity.getBlockPos()).add(0, 14.75 / 16, 0);
            Vec3 across = Vec3.atLowerCornerOf(facing.getClockWise().getNormal()).scale(4.5 / 16);
            Vec3 along = Vec3.atLowerCornerOf(facing.getNormal()).scale(4.0 / 16);
            DynamicLightManager.submit(DynamicLight.area(center, across, along, LAMP_COLOR, 1.25F, 0.18F), 0.035F);
        }
        BedrockBone boneX = machineMaxBlockModel.getBone("X");
        BedrockBone boneY = machineMaxBlockModel.getBone("Y");
        BedrockBone boneZ = machineMaxBlockModel.getBone("Z");
        float xo = boneX.x;
        float yo = boneY.y;
        float zo = boneZ.z;
        PrintingLayout layout = machineMaxBlockEntity.printingLayout;
        Vec3 point = machineMaxBlockEntity.updatePrintingPreview(partialTicks);
        boolean hasPrintingPreview = point != null
                && machineMaxBlockEntity.vehicleDisplay != null
                && machineMaxBlockEntity.vehicleDisplay.getTexture() != null;
        float bedY = PrintingLayout.BED_Y;
        if (hasPrintingPreview) {
            // 喷嘴只动 X、Z，平台和模型一起下降
            boneX.x = (float) (point.x - layout.origin().x) * layout.scale();
            boneZ.z = (float) (point.z - layout.origin().z) * layout.scale();
            bedY = PrintingLayout.PRINT_Y - (float) (point.y - layout.origin().y) * layout.scale();
            boneY.y = yo + bedY - PrintingLayout.BED_Y;
        }

        try {
            machineMaxBlockModel.renderToBuffer(poseStack, bufferSource,
                    RenderType.entityCutout(InternalAssets.MACHINE_MAX_BLOCK_TEXTURE),
                    BedrockModelRenderTypes.polyMeshCutout(InternalAssets.MACHINE_MAX_BLOCK_TEXTURE),
                    packedLight,
                    OverlayTexture.pack(0f, false)
            );
        } finally {
            boneX.x = xo;
            boneY.y = yo;
            boneZ.z = zo;
        }

        renderScreen(machineMaxBlockEntity, machineMaxBlockModel.getBone("screen"), partialTicks, poseStack, bufferSource);
        if (!hasPrintingPreview) {
            return;
        }

        poseStack.pushPose();
        try {
            float scale = layout.scale() / 16;
            poseStack.translate(0, bedY / 16, 0);
            poseStack.scale(scale, scale, scale);
            renderVehicle(machineMaxBlockEntity, poseStack, bufferSource, packedLight, machineMaxBlockEntity.visiblePrintingCubes);
        } finally {
            poseStack.popPose();
        }
    }

    private void renderScreen(MachineMaxBlockEntity machine, BedrockBone screen, float partialTicks,
                              PoseStack poseStack, MultiBufferSource bufferSource) {
        if (screen == null || screen.getChildren().isEmpty()) {
            return;
        }
        poseStack.pushPose();
        try {
            // 带倾角的面板是 screen 下的旋转方块，以正面中心为原点
            Matrix4f panel = screen.getChildren().get(0).getGlobalTransform();
            poseStack.mulPoseMatrix(panel);
            poseStack.last().normal().mul(new Matrix3f(panel));
            poseStack.mulPose(Axis.YP.rotationDegrees(180));
            poseStack.translate(0, 0, 0.26F / 16);
            poseStack.scale(1 / 512F, 1 / 512F, 1 / 512F);
            drawRect(poseStack, bufferSource, 0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, 0, 0xFF15181A);

            Level level = machine.getLevel();
            if (!machine.isCrafting() || level == null || machine.craftingVehicleId == null) {
                poseStack.translate(0, 0, 1);
                poseStack.scale(2.5F, -2.5F, 2.5F);
                font.drawInBatch(STANDBY, -font.width(STANDBY) / 2F, -font.lineHeight / 2F, 0xFFB3CF81,
                        false, poseStack.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                return;
            }

            float materialsWidth = 0;
            if (level.getRecipeManager().byKey(machine.craftingVehicleId).orElse(null) instanceof VehiclePrintingRecipe recipe) {
                materialsWidth = renderMaterials(recipe.getInputs(), level, poseStack, bufferSource);
            }
            PrintingLayout layout = machine.printingLayout;
            if (layout == null || machine.vehicleDisplay == null || machine.vehicleDisplay.getTexture() == null) {
                return;
            }

            float angle = (level.getGameTime() % ROTATION_TICKS + partialTicks) * Mth.TWO_PI / ROTATION_TICKS;
            float width = SCREEN_WIDTH - materialsWidth - 10;
            float height = layout.height() * Mth.cos(PREVIEW_PITCH) + layout.diameter() * Mth.sin(PREVIEW_PITCH);
            float scale = Math.min(width / layout.diameter(), (SCREEN_HEIGHT - 8) / height);
            if (!Float.isFinite(scale)) {
                return;
            }
            poseStack.translate(-materialsWidth / 2, 0, 1.5F);
            // 只压缩屏幕法线方向的深度，保留模型自身的光照和遮挡
            poseStack.last().pose().scale(1, 1, 0.015F);
            poseStack.mulPose(Axis.XP.rotation(PREVIEW_PITCH));
            poseStack.mulPose(Axis.YP.rotation(angle));
            poseStack.scale(scale, scale, scale);
            poseStack.translate(0, -layout.height() / 2, 0);
            renderVehicle(machine, poseStack, bufferSource, LightTexture.FULL_BRIGHT, machine.staticPrintingCubes);
        } finally {
            poseStack.popPose();
        }
    }

    private float renderMaterials(List<VehiclePrintingIngredient> inputs, Level level, PoseStack poseStack,
                                  MultiBufferSource bufferSource) {
        if (inputs.isEmpty()) {
            return 0;
        }
        int columns = Mth.ceil(Mth.sqrt(inputs.size() * 0.5F));
        int rows = Mth.positiveCeilDiv(inputs.size(), columns);
        float cell = Math.min(22, Math.min(56F / columns, (SCREEN_HEIGHT - 6) / rows));
        for (int i = 0; i < inputs.size(); i++) {
            ItemStack[] choices = inputs.get(i).ingredient().getItems();
            if (choices.length == 0) {
                continue;
            }
            ItemStack stack = choices[(int) (level.getGameTime() / 20 % choices.length)];
            float x = SCREEN_WIDTH / 2 - 3 - (columns - i % columns - 0.5F) * cell;
            float y = ((rows - 1) / 2F - i / columns) * cell;
            drawRect(poseStack, bufferSource, x, y, cell * 0.92F, cell * 0.92F, 0.5F, 0xFF323437);
            poseStack.pushPose();
            poseStack.translate(x, y, 1.5F);
            float size = cell * 0.8F;
            poseStack.scale(size, size, size);
            poseStack.last().pose().scale(1, 1, 0.05F);
            itemRenderer.renderStatic(stack, ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }
        return columns * cell + 3;
    }

    private static void drawRect(PoseStack poseStack, MultiBufferSource bufferSource, float x, float y,
                                 float width, float height, float z, int color) {
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.textBackground());
        float left = x - width / 2;
        float right = x + width / 2;
        float bottom = y - height / 2;
        float top = y + height / 2;
        buffer.vertex(pose, left, top, z).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        buffer.vertex(pose, left, bottom, z).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        buffer.vertex(pose, right, bottom, z).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        buffer.vertex(pose, right, top, z).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }

    private static void renderVehicle(MachineMaxBlockEntity machine, PoseStack poseStack, MultiBufferSource bufferSource,
                                      int packedLight, ICube[] cubes) {
        Vec3 origin = machine.printingLayout.origin();
        poseStack.translate(-origin.x, -origin.y, -origin.z);
        poseStack.mulPose(Axis.YP.rotation(MachineMaxBlockEntity.PRINTING_YAW));
        if (cubes.length > 0) {
            VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutout(machine.vehicleDisplay.getTexture()));
            PoseStack.Pose pose = poseStack.last();
            TreeGeometryWriter.writeCubes(cubes, consumer, pose.pose(), pose.normal(),
                    packedLight, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
        if (machine.printingLayout.meshTop() != null && cubes.length == machine.staticPrintingCubes.length) {
            renderPrintingPolyMeshes(machine, poseStack, bufferSource, packedLight);
        }
    }

    private static void renderPrintingPolyMeshes(MachineMaxBlockEntity blockEntity, PoseStack poseStack,
                                                  MultiBufferSource bufferSource, int packedLight) {
        TreeModelInstance instance = blockEntity.printingModelInstance;
        VertexConsumer consumer = bufferSource.getBuffer(BedrockModelRenderTypes.polyMeshCutout(blockEntity.vehicleDisplay.getTexture()));
        for (TreeBoneDefinition bone : instance.baseModel().bones()) {
            if (bone.polyMeshes().length == 0) {
                continue;
            }
            Matrix4f boneTransform = instance.getGlobalTransform(bone.index());
            PoseStack.Pose pose = poseStack.last();
            Matrix4f meshPose = new Matrix4f(pose.pose()).mul(boneTransform);
            Matrix3f meshNormal = new Matrix3f(pose.normal()).mul(instance.getGlobalNormal(bone.index()));
            TreeGeometryWriter.writePolyMeshes(bone.polyMeshes(), consumer, meshPose, meshNormal,
                    packedLight, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
    }

}

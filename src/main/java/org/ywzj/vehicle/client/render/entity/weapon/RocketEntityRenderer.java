package org.ywzj.vehicle.client.render.entity.weapon;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.entity.weapon.RocketEntity;

import static org.ywzj.vehicle.client.render.animation.util.PoseBlenders.BLENDER;

public class RocketEntityRenderer extends AmmoEntityRenderer<RocketEntity> {

    public RocketEntityRenderer(EntityRendererProvider.Context context) {
        super(context, RocketEntity::getWeaponId, InternalAssets.ROCKET_57MM_MODEL, InternalAssets.ROCKET_57MM_TEXTURE);
    }

    @Override
    public void render(RocketEntity rocket, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(rocket, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        Vec3 nozzleOffset = rocket.engineNozzleOffset;
        if (!rocket.isMotorBurning() || nozzleOffset == null || rocket.animationRunner == null) {
            return;
        }
        InternalAssets assets = ClientAssetsManager.INSTANCE.getInternalAssets();
        BakedModelInstance flameModel = assets.getRocketMotorFlameModel();
        rocket.animationRunner.tick();
        flameModel.applyPose(BLENDER.blend(flameModel.getBindPose(), rocket.animationRunner.evaluate()));
        poseStack.pushPose();
        try {
            poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, rocket.yRotO, rocket.getYRot())));
            poseStack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, rocket.xRotO, rocket.getXRot())));
            poseStack.translate(nozzleOffset.x, nozzleOffset.y, nozzleOffset.z);
            float nozzleDiameter = 36f * 11f / 85f;
            float scale = (rocket.getCaliber() / 1000f) * 16f / nozzleDiameter;
            poseStack.scale(scale, scale, scale);
            flameModel.renderToBuffer(poseStack, bufferSource,
                    RenderType.beaconBeam(InternalAssets.ROCKET_MOTOR_FLAME_TEXTURE, true),
                    BedrockModelRenderTypes.polyMeshCutout(InternalAssets.ROCKET_MOTOR_FLAME_TEXTURE),
                    packedLight,
                    OverlayTexture.pack(0f, false));
        } finally {
            poseStack.popPose();
            flameModel.applyPose(flameModel.getBindPose());
        }
    }

}

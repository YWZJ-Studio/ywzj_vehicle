package org.ywzj.vehicle.client.render.entity.weapon;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.client.render.LateTranslucentRenderPass;
import org.ywzj.vehicle.client.render.ModRenderTypes;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.entity.weapon.MissileEntity;
import org.ywzj.vehicle.entity.weapon.RocketEntity;

import static org.ywzj.vehicle.client.render.animation.util.PoseBlenders.BLENDER;

public class RocketPropelledEntityRenderer<T extends AmmoEntity> extends AmmoEntityRenderer<T> {

    public RocketPropelledEntityRenderer(EntityRendererProvider.Context context, ResourceLocation defaultModel,
                                         ResourceLocation defaultTexture) {
        super(context, AmmoEntity::getWeaponId, defaultModel, defaultTexture);
    }

    @Override
    public void render(T ammo, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(ammo, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        Vec3 nozzleOffset;
        float motorTicks = ammo.tickCount + partialTick;
        if (ammo instanceof RocketEntity rocket && rocket.isMotorBurning()) {
            nozzleOffset = rocket.engineNozzleOffset;
        } else if (ammo instanceof MissileEntity missile && missile.isMotorBurning()) {
            nozzleOffset = missile.engineNozzleOffset;
            motorTicks -= missile.coldLaunchTimeTick;
        } else {
            return;
        }
        if (nozzleOffset == null) {
            return;
        }
        InternalAssets assets = ClientAssetsManager.INSTANCE.getInternalAssets();
        BakedModelInstance flameModel = assets.getRocketMotorFlameModel();
        var animation = assets.getRocketMotorFlameAnimation();
        float duration = animation.getSpecifiedEndTimeS();
        float time = duration > 0 ? (motorTicks / 20f) % duration : 0f;
        poseStack.pushPose();
        try {
            flameModel.applyPose(BLENDER.blend(flameModel.getBindPose(), animation.evaluate(time)));
            poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, ammo.yRotO, ammo.getYRot())));
            poseStack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, ammo.xRotO, ammo.getXRot())));
            poseStack.translate(nozzleOffset.x, nozzleOffset.y, nozzleOffset.z);
            // 加力尾焰的 burner 端面宽 22 个模型单位，按弹径缩放到喷口。
            float scale = (ammo.getCaliber() / 1000f) * 16f / 22f;
            poseStack.scale(scale, scale, scale);
            flameModel.renderToBuffer(poseStack, LateTranslucentRenderPass.getBufferSource(bufferSource),
                    ModRenderTypes.afterburner(InternalAssets.AFTERBURNER_FLAME_TEXTURE, VertexFormat.Mode.QUADS),
                    ModRenderTypes.afterburner(InternalAssets.AFTERBURNER_FLAME_TEXTURE, VertexFormat.Mode.TRIANGLES),
                    packedLight,
                    OverlayTexture.pack(0f, false));
        } finally {
            poseStack.popPose();
            flameModel.applyPose(flameModel.getBindPose());
        }
    }

}

package org.ywzj.vehicle.client.render.entity.weapon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.api.client.light.DynamicLight;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.client.resource.vehicle.AmmoDisplay;
import org.ywzj.vehicle.entity.weapon.BulletEntity;
import org.ywzj.vehicle.resource.BedrockModelLoader;
import org.ywzj.vehicle.util.VectorUtil;

public class BulletEntityRenderer extends AmmoEntityRenderer<BulletEntity> {

    public record Trail(Vec3 position, float pitch, float yaw, float length, float width) {

        public DynamicLight light(AmmoDisplay.Light light) {
            Vec3 end = position.add(VectorUtil.rotToVec(pitch, yaw).scale(length));
            return DynamicLight.line(position, end, light.color(), light.radius(), light.intensity());
        }

    }

    public BulletEntityRenderer(EntityRendererProvider.Context pContext) {
        super(pContext, BulletEntity::getWeaponId, null, null);
    }

    @Nullable
    public static Trail trail(BulletEntity bullet, float partialTicks) {
        if (bullet.getStartPos() == null) return null;
        Vec3 position = bullet.getPosition(partialTicks);
        double distance = position.distanceTo(bullet.getStartPos());
        if (distance <= 1) return null;
        float length = (float) Math.min(0.3 * bullet.getDeltaMovement().length(), distance * 0.8);
        float width = Math.min(0.04f * bullet.getCaliber() / 7.62f, 0.2f);
        if (length <= 0 || width <= 0) return null;
        return new Trail(position, Mth.lerp(partialTicks, bullet.xRotO, bullet.getXRot()),
                Mth.rotLerp(partialTicks, bullet.yRotO, bullet.getYRot()), length, width);
    }

    @Override
    public void render(BulletEntity bullet, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(bullet, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
        Trail trail = trail(bullet, partialTicks);
        if (trail == null) return;
        var model = BedrockModelLoader.getModel(InternalAssets.BASIC_BULLET_MODEL);
        poseStack.pushPose();
        {
            poseStack.mulPose(Axis.YP.rotationDegrees(-trail.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(trail.pitch));
            poseStack.translate(0, 0, trail.length / 2.0);
            poseStack.scale(trail.width, trail.width, trail.length);
            RenderType type = RenderType.energySwirl(InternalAssets.BASIC_BULLET_TEXTURE, 15, 15);
            VertexConsumer builder = bufferSource.getBuffer(type);
            model.renderToBuffer(poseStack, builder, packedLight, OverlayTexture.NO_OVERLAY, bullet.getTracerR(), bullet.getTracerG(), bullet.getTracerB(), 1);
        }
        poseStack.popPose();
    }

    @Override
    protected int getBlockLightLevel(@NotNull BulletEntity entityBullet, @NotNull BlockPos blockPos) {
        return 15;
    }

}

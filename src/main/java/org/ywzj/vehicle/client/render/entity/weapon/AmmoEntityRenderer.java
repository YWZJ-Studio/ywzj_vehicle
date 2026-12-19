package org.ywzj.vehicle.client.render.entity.weapon;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.AnimationRateLimiter;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.maydaymemory.mae.basic.Pose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.AmmoDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleBedrockModel;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.resource.BedrockModelLoader;

import java.util.Optional;
import java.util.function.Function;

import static org.ywzj.vehicle.client.render.animation.util.PoseBlenders.BLENDER;

public class AmmoEntityRenderer<T extends AmmoEntity> extends EntityRenderer<T> {

    private final Function<T, ResourceLocation> weaponIdGetter;
    private final ResourceLocation defaultModel;
    private final ResourceLocation defaultTexture;

    public AmmoEntityRenderer(EntityRendererProvider.Context pContext,
                              Function<T, ResourceLocation> weaponIdGetter,
                              ResourceLocation defaultModel,
                              ResourceLocation defaultTexture) {
        super(pContext);
        this.weaponIdGetter = weaponIdGetter;
        this.defaultModel = defaultModel;
        this.defaultTexture = defaultTexture;
    }

    @Override
    public boolean shouldRender(T pEntity, Frustum pCamera, double pCamX, double pCamY, double pCamZ) {
        return true;
    }

    @Override
    public void render(T ammoEntity, float pEntityYaw, float pPartialTick, PoseStack pPoseStack, MultiBufferSource bufferSource, int pPackedLight) {
        pPoseStack.pushPose();
        {
            Vec3 root = new Vec3(0, 0, 0);
            pPoseStack.rotateAround(Axis.YP.rotationDegrees(-Mth.rotLerp(pPartialTick, ammoEntity.yRotO, ammoEntity.getYRot())), (float) root.x, (float) root.y, (float) root.z);
            pPoseStack.rotateAround(Axis.XP.rotationDegrees(Mth.lerp(pPartialTick, ammoEntity.xRotO, ammoEntity.getXRot())), (float) root.x, (float) root.y, (float) root.z);
            VehicleBedrockModel ammoModel = null;
            ResourceLocation ammoTexture = null;
            Optional<AmmoDisplay> weaponDisplayOptional = ClientAssetsManager.INSTANCE.getWeaponDisplay(weaponIdGetter.apply(ammoEntity));
            if (weaponDisplayOptional.isPresent()) {
                AmmoDisplay weaponDisplay = weaponDisplayOptional.get();
                if (weaponDisplay.getModel() != null) {
                    ammoModel = weaponDisplay.getModel();
                }
                if (weaponDisplay.getTexture() != null) {
                    ammoTexture = weaponDisplay.getTexture();
                }
            }
            if (ammoModel == null || ammoTexture == null) {
                if (defaultModel != null && defaultTexture != null) {
                    VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityCutout(defaultTexture));
                    BedrockModelLoader.getModel(defaultModel).renderToBuffer(pPoseStack, buffer, pPackedLight, OverlayTexture.NO_OVERLAY);
                }
                pPoseStack.popPose();
                return;
            }
            if (!ammoModel.hasBakedModel()) {
                pPoseStack.popPose();
                return;
            }
            BakedModelInstance modelInstance = ammoEntity.getModelInstance();
            var animationRunner = ammoEntity.getAnimationRunner();
            if (animationRunner != null) {
                animationRunner.tick();
                AnimationRateLimiter<Pose> animationRateLimiter = ammoEntity.getAnimationRateLimiter();
                Pose pose = animationRateLimiter.update(() -> BLENDER.blend(modelInstance.getBindPose(), animationRunner.evaluate()));
                if (pose != ammoEntity.lastPose) {
                    modelInstance.applyPose(pose);
                    ammoEntity.lastPose = pose;
                }
            }
            ammoModel.renderToBuffer(modelInstance, pPoseStack, bufferSource, ammoTexture, pPackedLight);
            ammoModel.applyPose(ammoModel.getBindPose());
        }
        pPoseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(T pEntity) {
        return null;
    }

}

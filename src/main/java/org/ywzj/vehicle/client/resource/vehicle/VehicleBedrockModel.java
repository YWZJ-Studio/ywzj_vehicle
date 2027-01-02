package org.ywzj.vehicle.client.resource.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.client.render.LateTranslucentRenderPass;
import org.ywzj.vehicle.client.render.ModRenderTypes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 载具外观模型
 * 基于烘焙模型创建姿态实例，负责整车、部件和特殊骨骼效果的渲染
 */
public final class VehicleBedrockModel {

    static final Pattern ILLUMINATED_BONE_PATTERN = Pattern.compile("^illum_.*");
    private final BakedBedrockModel bakedModel;
    private final BakedModelInstance defaultModelInstance;
    private final List<BakedSpecialBoneEntry> bakedSpecialBoneEntries;

    public record BakedSpecialBoneEntry(int boneIndex, SpecialBoneEffect effect) {}

    public VehicleBedrockModel(BakedBedrockModel bakedModel, List<SpecialBoneEffect> specialBoneEffects) {
        this.bakedModel = bakedModel;
        this.defaultModelInstance = createBakedInstance();
        this.bakedSpecialBoneEntries = new ArrayList<>();
        Map<String, SpecialBoneEffect> byBone = new LinkedHashMap<>();
        for (SpecialBoneEffect effect : specialBoneEffects) {
            if (effect.isValid()) {
                byBone.put(effect.bone, effect);
            }
        }
        for (SpecialBoneEffect effect : byBone.values()) {
            int index = bakedModel.getIndex(effect.bone);
            if (index >= 0) {
                bakedSpecialBoneEntries.add(new BakedSpecialBoneEntry(index, effect));
            }
        }
    }

    public BakedModelInstance createBakedInstance() {
        BakedModelInstance instance = bakedModel.createInstance();
        instance.resetPose();
        for (BoneState bone : instance.getBoneIndexes()) {
            bone.illuminated = ILLUMINATED_BONE_PATTERN.matcher(bone.name()).matches();
        }
        return instance;
    }

    @OnlyIn(Dist.CLIENT)
    public void renderToBuffer(PoseStack poseStack, MultiBufferSource bufferSource, ResourceLocation texture, int packedLight) {
        renderToBuffer(defaultModelInstance, poseStack, bufferSource, texture, packedLight);
    }

    @OnlyIn(Dist.CLIENT)
    public void renderToBuffer(BakedModelInstance instance, PoseStack poseStack, MultiBufferSource bufferSource, ResourceLocation texture, int packedLight) {
        setSpecialBoneVisible(instance, false);
        instance.renderToBuffer(poseStack, bufferSource,
                RenderType.entityCutout(texture),
                BedrockModelRenderTypes.polyMeshCutout(texture),
                packedLight,
                OverlayTexture.NO_OVERLAY);
    }

    @OnlyIn(Dist.CLIENT)
    public void renderSpecialBones(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        renderSpecialBones(defaultModelInstance, poseStack, bufferSource, null, packedLight, packedOverlay, null);
    }

    @OnlyIn(Dist.CLIENT)
    public void renderSpecialBones(BakedModelInstance instance, PoseStack poseStack, MultiBufferSource bufferSource, ResourceLocation texture, int packedLight, int packedOverlay, List<BoneState> invisibleBones) {
        renderSpecialBones(instance, poseStack, bufferSource, texture, packedLight, packedOverlay, invisibleBones, -1);
    }

    @OnlyIn(Dist.CLIENT)
    private void renderSpecialBones(BakedModelInstance instance, PoseStack poseStack, MultiBufferSource bufferSource,
                                    ResourceLocation texture, int packedLight, int packedOverlay,
                                    List<BoneState> invisibleBones, int rootIndex) {
        setSpecialBoneVisible(instance, true);
        if (invisibleBones != null) {
            invisibleBones.forEach(invisibleBone -> invisibleBone.visible = false);
        }
        MultiBufferSource lateTranslucentBufferSource = LateTranslucentRenderPass.getBufferSource(bufferSource);
        for (BakedSpecialBoneEntry entry : bakedSpecialBoneEntries) {
            if (instance.getBone(entry.boneIndex) == null || !isVisible(instance, entry.boneIndex, rootIndex)) {
                continue;
            }
            ResourceLocation effectTexture = entry.effect.texture != null ? entry.effect.texture : texture;
            switch (entry.effect.type) {
                case MUZZLE_FLASH -> {
                    RenderType type = ModRenderTypes.muzzleFlash(effectTexture);
                    instance.renderSingleBone(poseStack, entry.boneIndex, lateTranslucentBufferSource, type, type, packedLight,
                            packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F, true);
                }
                case TRANSPARENT -> {
                    var bone = instance.baseModel().bones()[entry.boneIndex];
                    if (bone.hasQuadsInTree()) {
                        instance.renderSingleBonePass(poseStack, entry.boneIndex,
                                lateTranslucentBufferSource.getBuffer(ModRenderTypes.cubeTransparent(effectTexture)),
                                packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F, true, true);
                    }
                    if (bone.hasVerticesInTree()) {
                        instance.renderSingleBonePass(poseStack, entry.boneIndex,
                                lateTranslucentBufferSource.getBuffer(ModRenderTypes.polyMeshTransparent(effectTexture)),
                                packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F, false, true);
                    }
                }
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    public void renderPart(BakedModelInstance instance, int boneIndex, PoseStack poseStack,
                           MultiBufferSource bufferSource, ResourceLocation texture, int packedLight) {
        BoneState[] bones = instance.getBoneIndexes();
        boolean[] visibility = new boolean[bones.length];
        List<BoneState> hiddenBones = new ArrayList<>();
        for (int i = 0; i < bones.length; i++) {
            visibility[i] = bones[i].visible;
            if (!visibility[i] && bones[i].index() != boneIndex) {
                hiddenBones.add(bones[i]);
            }
        }
        try {
            instance.getBone(boneIndex).visible = true;
            setSpecialBoneVisible(instance, false);
            instance.renderSingleBone(poseStack, boneIndex, bufferSource,
                    RenderType.entityCutout(texture), BedrockModelRenderTypes.polyMeshCutout(texture),
                    packedLight, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1, false);
            renderSpecialBones(instance, poseStack, bufferSource, texture, packedLight,
                    OverlayTexture.NO_OVERLAY, hiddenBones, boneIndex);
        } finally {
            for (int i = 0; i < bones.length; i++) {
                bones[i].visible = visibility[i];
            }
        }
    }

    private static boolean isVisible(BakedModelInstance instance, int index, int rootIndex) {
        for (BoneState bone = instance.getBone(index); bone != null; bone = instance.getBone(bone.parentIndex())) {
            if (!bone.visible) {
                return false;
            }
            if (bone.index() == rootIndex) {
                return true;
            }
        }
        return rootIndex < 0;
    }

    private void setSpecialBoneVisible(BakedModelInstance instance, boolean visible) {
        for (BakedSpecialBoneEntry entry : bakedSpecialBoneEntries) {
            BoneState bone = instance.getBone(entry.boneIndex);
            if (bone != null) {
                bone.visible = visible;
            }
        }
    }

    public boolean hasBakedModel() {
        return bakedModel != null;
    }

    public BakedBedrockModel getBakedModel() {
        return bakedModel;
    }

    public BakedModelInstance getDefaultModelInstance() {
        return defaultModelInstance;
    }

}

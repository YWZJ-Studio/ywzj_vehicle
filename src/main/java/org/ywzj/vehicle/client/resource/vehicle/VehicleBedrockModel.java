package org.ywzj.vehicle.client.resource.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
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

import java.util.*;
import java.util.regex.Pattern;

/**
 * 兼容 v1 运行时骨骼模型的载具模型，同时可选地附带 v2 烘焙定义。
 * 专用渲染器继续使用本类继承的 v1 API；只有通用载具渲染器会使用 baked 实例。
 */
public class VehicleBedrockModel extends BedrockModel {

    private static final Pattern ILLUMINATED_BONE_PATTERN = Pattern.compile("^illum_.*");
    private final BakedBedrockModel bakedModel;
    private final BakedModelInstance defaultModelInstance;
    private final List<BakedSpecialBoneEntry> bakedSpecialBoneEntries;

    public record BakedSpecialBoneEntry(int boneIndex, SpecialBoneEffect effect) {}

    public VehicleBedrockModel(BedrockModelPOJO pojo, List<SpecialBoneEffect> specialBoneEffects) {
        this(pojo, specialBoneEffects, null);
    }

    public VehicleBedrockModel(BedrockModelPOJO pojo, List<SpecialBoneEffect> specialBoneEffects, BakerOptions bakerOptions) {
        super(pojo);
        Map<String, SpecialBoneEffect> specialBoneMap = new LinkedHashMap<>();
        if (specialBoneEffects != null) {
            for (SpecialBoneEffect effect : specialBoneEffects) {
                if (effect.isValid()) {
                    specialBoneMap.put(effect.bone, effect);
                }
            }
        }
        this.boneMap.forEach((name, bone) -> {
            if (ILLUMINATED_BONE_PATTERN.matcher(name).matches()) {
                bone.illuminated = true;
            }
        });

        if (bakerOptions != null) {
            Set<String> preservedBones = new HashSet<>(bakerOptions.preservedBones());
            preservedBones.addAll(specialBoneMap.keySet());
            Set<Pattern> preservedBonePatterns = new HashSet<>(bakerOptions.preservedBonePatterns());
            preservedBonePatterns.add(ILLUMINATED_BONE_PATTERN);
            BakerOptions options = new BakerOptions(
                    bakerOptions.animatedBones(),
                    preservedBones,
                    preservedBonePatterns,
                    bakerOptions.bakeStaticGeometry(),
                    bakerOptions.debugFoldedTree(),
                    true
            );
            this.bakedModel = BakedBedrockModel.bake(pojo, options);
            this.defaultModelInstance = this.bakedModel.createInstance();
            this.bakedSpecialBoneEntries = new ArrayList<>();
            for (SpecialBoneEffect effect : specialBoneMap.values()) {
                int boneIndex = bakedModel.getIndex(effect.bone);
                if (boneIndex >= 0) {
                    bakedSpecialBoneEntries.add(new BakedSpecialBoneEntry(boneIndex, effect));
                }
            }
        } else {
            this.bakedModel = null;
            this.defaultModelInstance = null;
            this.bakedSpecialBoneEntries = List.of();
        }
    }

    public BakedModelInstance createBakedInstance() {
        if (bakedModel == null) {
            throw new IllegalStateException("This display does not enable a baked model");
        }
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
        for (BakedSpecialBoneEntry entry : bakedSpecialBoneEntries) {
            if (instance.getBone(entry.boneIndex) == null || !isVisible(instance, entry.boneIndex, rootIndex)) {
                continue;
            }
            ResourceLocation effectTexture = entry.effect.texture != null ? entry.effect.texture : texture;
            switch (entry.effect.type) {
                case MUZZLE_FLASH -> {
                    RenderType type = ModRenderTypes.muzzleFlash(effectTexture);
                    instance.renderSingleBone(poseStack, entry.boneIndex, bufferSource, type, type, packedLight,
                            packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F, true);
                }
                case TRANSPARENT -> {
                    MultiBufferSource buffers = LateTranslucentRenderPass.getBufferSource(bufferSource);
                    var bone = instance.baseModel().bones()[entry.boneIndex];
                    if (bone.hasQuadsInTree()) {
                        instance.renderSingleBonePass(poseStack, entry.boneIndex,
                                buffers.getBuffer(ModRenderTypes.cubeTransparent(effectTexture)),
                                packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, 1.0F, true, true);
                    }
                    if (bone.hasVerticesInTree()) {
                        instance.renderSingleBonePass(poseStack, entry.boneIndex,
                                buffers.getBuffer(ModRenderTypes.polyMeshTransparent(effectTexture)),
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

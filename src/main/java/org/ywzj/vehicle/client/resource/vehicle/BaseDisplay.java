package org.ywzj.vehicle.client.resource.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.BoneIndexProvider;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.ModelBakery;
import org.ywzj.vehicle.client.resource.animation.AnimationControllerDefinition;
import org.ywzj.vehicle.client.resource.animation.PoseNodeDefinition;

import java.util.*;

/**
 * 基础显示配置实例
 * 只保留基本的模型、纹理、动画、音效等资源信息
 */
public class BaseDisplay {

    protected ResourceLocation displayId;
    protected ResourceLocation displayGroup;
    protected ResourceLocation modelPath;
    protected VehicleBedrockModel model;
    protected ResourceLocation texture;
    protected ResourceLocation slotTexture;
    protected ResourceLocation animationPath;
    protected Map<String, BedrockAnimation> animations = Map.of();
    protected ResourceLocation animationControllerPath;
    protected Map<String, SoundEvent> soundEvents = new HashMap<>();
    protected String description;
    protected String tabName;
    protected int tabIndex;
    protected ResourceLocation tabIcon;
    protected List<SpecialBoneEffect> specialBoneEffects = new ArrayList<>();

    public BaseDisplay() {}

    public BaseDisplay(BaseDisplayPojo pojo) {
        this.displayGroup = pojo.displayGroup;
        this.modelPath = pojo.model;
        this.texture = pojo.texture;
        this.slotTexture = pojo.slotTexture;
        this.animationPath = pojo.animations;
        this.animationControllerPath = pojo.animationController;
        this.specialBoneEffects = pojo.specialBoneEffects == null ? List.of() : List.copyOf(pojo.specialBoneEffects);

        if (pojo.sounds != null) {
            pojo.sounds.forEach((soundName, soundResourceLocation) ->
                    soundEvents.put(soundName, SoundEvent.createVariableRangeEvent(soundResourceLocation)));
        }

        this.description = pojo.description;
        this.tabName = pojo.tabName;
        this.tabIndex = pojo.tabIndex;
        this.tabIcon = pojo.tabIcon;
    }

    /**
     * 提交模型烘焙任务
     * @return 烘焙完成后由客户端线程执行的初始化任务
     */
    public Runnable prepareModels(ModelBakery bakery) {
        if (modelPath == null) {
            return () -> {};
        }
        var animation = ClientAssetsManager.INSTANCE.getAnimation(animationPath).orElse(null);
        Set<String> animated = animation == null ? Set.of() : BakerOptions.collectAnimatedBones(animation);
        var pendingModel = bakery.bake(modelPath, createBakerOptions(animated));
        return () -> {
            var baked = pendingModel.join();
            if (baked == null) {
                return;
            }
            model = new VehicleBedrockModel(baked, specialBoneEffects);
            if (animation != null) {
                var map = new HashMap<String, BedrockAnimation>();
                for (var clip : BedrockAnimation.createAnimation(animation, baked)) {
                    map.put(clip.getName(), clip);
                }
                animations = map;
            }
        };
    }

    @Nullable
    protected BoneIndexProvider getAnimationIndexProvider() {
        return model == null ? null : model.getBakedModel();
    }

    private BakerOptions createBakerOptions(Set<String> animatedBones) {
        Set<String> preservedBones = new LinkedHashSet<>(animatedBones);
        if (animationControllerPath != null) {
            AnimationControllerDefinition controller = ClientAssetsManager.INSTANCE
                    .getAnimationControllerDefinition(animationControllerPath)
                    .orElse(null);
            if (controller == null) {
                // 控制器缺失时无法确定脚本引用的骨骼，保留完整骨骼树供静态渲染
                return new BakerOptions(animatedBones, preservedBones, Set.of(ModelBakery.ALL_BONES), true, false, true);
            }
            collectControllerBindingBones(controller.getGraph(), preservedBones);
            var script = controller.resolveScript(ClientAssetsManager.INSTANCE.getScriptManager());
            preservedBones.addAll(ScriptBoneCollector.collect(controller, script));
        }
        for (SpecialBoneEffect effect : specialBoneEffects) {
            if (effect.isValid()) {
                preservedBones.add(effect.bone);
            }
        }
        return new BakerOptions(animatedBones, preservedBones,
                Set.of(VehicleBedrockModel.ILLUMINATED_BONE_PATTERN), true, false, true);
    }

    private static void collectControllerBindingBones(@Nullable PoseNodeDefinition node, Set<String> preservedBones) {
        if (node == null) {
            return;
        }
        if (node.getSpecialBindings() != null) {
            for (PoseNodeDefinition.SpecialBindingDefinition binding : node.getSpecialBindings()) {
                addBones(preservedBones, binding.getBones());
            }
        }
        if (node.getPartBindings() != null) {
            for (PoseNodeDefinition.PartBindingDefinition binding : node.getPartBindings()) {
                addBone(preservedBones, binding.getBone());
            }
        }
        if (node.getInputs() != null) {
            for (PoseNodeDefinition input : node.getInputs()) {
                collectControllerBindingBones(input, preservedBones);
            }
        }
        collectControllerBindingBones(node.getA(), preservedBones);
        collectControllerBindingBones(node.getB(), preservedBones);
        collectControllerBindingBones(node.getBase(), preservedBones);
        collectControllerBindingBones(node.getAdd(), preservedBones);
        if (node.getLayers() != null) {
            for (PoseNodeDefinition.LayerDefinition layer : node.getLayers()) {
                collectControllerBindingBones(layer.getPose(), preservedBones);
            }
        }
    }

    private static void addBones(Set<String> preservedBones, @Nullable List<String> bones) {
        if (bones == null) {
            return;
        }
        for (String bone : bones) {
            addBone(preservedBones, bone);
        }
    }

    private static void addBone(Set<String> preservedBones, @Nullable String bone) {
        if (bone != null && !bone.isBlank()) {
            preservedBones.add(bone);
        }
    }

    public ResourceLocation getDisplayId() {
        return displayId;
    }

    public void setDisplayId(ResourceLocation displayId) {
        this.displayId = displayId;
    }

    public ResourceLocation getDisplayGroup() {
        return displayGroup != null ? displayGroup : modelPath;
    }

    public ResourceLocation getModelPath() {
        return modelPath;
    }

    public VehicleBedrockModel getModel() {
        return model;
    }

    public ResourceLocation getTexture() {
        return texture;
    }

    public ResourceLocation getSlotTexture() {
        return slotTexture;
    }

    public Map<String, BedrockAnimation> getAnimations() {
        return animations;
    }

    public ResourceLocation getAnimationControllerPath() {
        return animationControllerPath;
    }

    public Map<String, SoundEvent> getSoundEvents() {
        return soundEvents;
    }

    public String getDescription() {
        return description;
    }

    public String getTabName() {
        return tabName;
    }

    public int getTabIndex() {
        return tabIndex;
    }

    public ResourceLocation getTabIcon() {
        return tabIcon;
    }

    public List<SpecialBoneEffect> getSpecialBoneEffects() {
        return specialBoneEffects;
    }

}

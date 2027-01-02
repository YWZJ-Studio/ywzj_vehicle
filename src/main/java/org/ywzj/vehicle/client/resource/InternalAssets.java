package org.ywzj.vehicle.client.resource;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.model.HandedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.maydaymemory.mae.basic.BasicAnimation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.YwzjVehicle;

import java.io.IOException;
import java.util.Map;
import java.util.stream.Collectors;

public class InternalAssets {

    public static final ResourceLocation BASIC_BULLET_MODEL = YwzjVehicle.modLocation("entity/basic_bullet");
    public static final ResourceLocation BASIC_BULLET_TEXTURE = YwzjVehicle.modLocation("textures/entity/basic_bullet.png");
    public static final ResourceLocation GRENADE_40MM_MODEL = YwzjVehicle.modLocation("entity/grenade_40mm");
    public static final ResourceLocation GRENADE_40MM_TEXTURE = YwzjVehicle.modLocation("textures/entity/grenade_40mm.png");
    public static final ResourceLocation ROCKET_57MM_MODEL = YwzjVehicle.modLocation("entity/rocket_57mm");
    public static final ResourceLocation ROCKET_57MM_TEXTURE = YwzjVehicle.modLocation("textures/entity/rocket_57mm.png");
    public static final ResourceLocation AERIAL_BOMB_MODEL = YwzjVehicle.modLocation("entity/aerial_bomb");
    public static final ResourceLocation AERIAL_BOMB_TEXTURE = YwzjVehicle.modLocation("textures/entity/aerial_bomb.png");
    public static final ResourceLocation MISSILE_AKD10_MODEL = YwzjVehicle.modLocation("entity/missile_akd10");
    public static final ResourceLocation MISSILE_AKD10_TEXTURE = YwzjVehicle.modLocation("textures/entity/missile_akd10.png");
    public static final ResourceLocation DECOY_FLARE_TEXTURE = YwzjVehicle.modLocation("textures/entity/decoy_flare.png");
    public static final ResourceLocation DECORATION_ITEM_TEXTURE = YwzjVehicle.modLocation("textures/item/decoration_item.png");
    public static final ResourceLocation REPAIR_TOOL_MODEL = YwzjVehicle.modLocation("item/repair_tool");
    public static final ResourceLocation REPAIR_TOOL_TEXTURE = YwzjVehicle.modLocation("textures/bedrock/item/repair_tool.png");
    public static final ResourceLocation REPAIR_TOOL_SLOT_TEXTURE = YwzjVehicle.modLocation("textures/item/repair_tool.png");
    public static final ResourceLocation REPAIR_TOOL_ANIMATION = YwzjVehicle.modLocation("item/repair_tool.animation");
    public static final ResourceLocation AFTERBURNER_FLAME_MODEL = YwzjVehicle.modLocation("effect/afterburner_flame");
    public static final ResourceLocation AFTERBURNER_FLAME_TEXTURE = YwzjVehicle.modLocation("textures/effect/afterburner_flame.png");
    public static final ResourceLocation AFTERBURNER_FLAME_ANIMATION = YwzjVehicle.modLocation("effect/afterburner_flame.animation");
    public static final ResourceLocation MACHINE_MAX_BLOCK_MODEL = YwzjVehicle.modLocation("block/machine_max_block");
    public static final ResourceLocation MACHINE_MAX_BLOCK_TEXTURE = YwzjVehicle.modLocation("textures/block/machine_max_block.png");
    public static final ResourceLocation GAS_STATION_BLOCK_MODEL = YwzjVehicle.modLocation("block/gas_station_block");
    public static final ResourceLocation GAS_STATION_BLOCK_TEXTURE = YwzjVehicle.modLocation("textures/block/gas_station_block.png");
    public static final ResourceLocation OPTICAL_SCOPE_DISPLAY = YwzjVehicle.modLocation("optical_scope");
    private HandedBedrockModel repairToolModel;
    private Map<String, BedrockAnimation> repairToolAnimations;
    private BakedModelInstance rocketMotorFlameModel;
    private BedrockAnimation rocketMotorFlameAnimation;

    Runnable prepareModels(ModelBakery bakery, ResourceManager resources) {
        var pendingAfterburnerModel = bakery.bake(AFTERBURNER_FLAME_MODEL, ModelBakery.PRESERVE_ALL_BONES);
        return () -> {
            loadRepairTool(resources);
            var baked = pendingAfterburnerModel.join();
            if (baked == null) {
                throw new IllegalStateException("Failed to load afterburner flame model.");
            }
            rocketMotorFlameModel = baked.createInstance();
            for (var bone : rocketMotorFlameModel.getBoneIndexes()) {
                bone.illuminated = true;
            }
            rocketMotorFlameAnimation = ClientAssetsManager.INSTANCE.getAnimation(AFTERBURNER_FLAME_ANIMATION)
                    .map(pojo -> BedrockAnimation.createAnimation(pojo, baked))
                    .flatMap(animations -> animations.stream()
                            .filter(clip -> "afterburner_loop".equals(clip.getName()))
                            .findFirst())
                    .orElseThrow(() -> new IllegalStateException("Failed to load afterburner_loop animation."));
        };
    }

    private void loadRepairTool(ResourceManager resources) {
        try {
            repairToolModel = new HandedBedrockModel(ModelBakery.read(resources, REPAIR_TOOL_MODEL), null);
            repairToolModel.getBone("fire").illuminated = true;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load repair tool model.", e);
        }
        repairToolAnimations = ClientAssetsManager.INSTANCE.getAnimation(REPAIR_TOOL_ANIMATION)
                .map(pojo -> {
                    return BedrockAnimation.createAnimation(pojo, repairToolModel)
                            .stream()
                            .collect(Collectors.toMap(BasicAnimation::getName, anim -> anim));
                })
                .orElseThrow(()-> new IllegalStateException("Failed to load repair tool animation. The mod may be corrupted."));
    }

    @NotNull
    public HandedBedrockModel getRepairToolModel() {
        return repairToolModel;
    }

    @NotNull
    public Map<String, BedrockAnimation> getRepairToolAnimations() {
        return repairToolAnimations;
    }

    @NotNull
    public BakedModelInstance getRocketMotorFlameModel() {
        return rocketMotorFlameModel;
    }

    @NotNull
    public BedrockAnimation getRocketMotorFlameAnimation() {
        return rocketMotorFlameAnimation;
    }

}

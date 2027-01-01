package org.ywzj.vehicle.custom.part.data;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockBone;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.util.SoundUtil;
import org.ywzj.vehicle.vehicle.structure.SwitchAnimation;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeGroup;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;

public class SwitchableUnitData extends PartUnitData {

    protected String switchAnimationName;
    protected SwitchAnimation switchAnimation;
    private final SoundEvent openSound;
    private final SoundEvent closeSound;

    public SwitchableUnitData(String id) {
        super(id);
        this.openSound = SoundEvents.IRON_TRAPDOOR_OPEN;
        this.closeSound = SoundEvents.IRON_TRAPDOOR_CLOSE;
    }

    public SwitchableUnitData(SwitchableUnitPojo pojo) {
        super(pojo);
        this.switchAnimationName = pojo.switchAnimation;
        this.openSound = SoundUtil.resolveSound(pojo.openSound, SoundEvents.IRON_TRAPDOOR_OPEN);
        this.closeSound = SoundUtil.resolveSound(pojo.closeSound, SoundEvents.IRON_TRAPDOOR_CLOSE);
    }

    public SoundEvent getSwitchSound(boolean open) {
        return open ? openSound : closeSound;
    }

    public void initSwitchAnimation(BedrockModel model, Map<String, BedrockAnimation> animations,
                                    Map<BedrockBone, VehicleCubeGroup> groups, Set<BedrockBone> partBones) {
        if (switchAnimationName == null || switchAnimationName.isBlank()) {
            return;
        }
        var animation = animations.get(switchAnimationName);
        var bone = model.getBone(structureBone);
        if (structureGroup == null || bone == null || animation == null) {
            YwzjVehicle.LOGGER.warn("Cannot bind switch animation {} to bone {} for part {}", switchAnimationName, structureBone, id);
            return;
        }
        switchAnimation = new SwitchAnimation(animation);
        partCubeOBBs = new ArrayList<>();
        bindBone(bone, groups, partBones);
    }

    private void bindBone(BedrockBone bone, Map<BedrockBone, VehicleCubeGroup> groups, Set<BedrockBone> partBones) {
        var group = groups.get(bone);
        switchAnimation.addBone(bone, group);
        for (var cube : group.cubeOBBs) {
            if (!partCubeOBBs.contains(cube)) {
                partCubeOBBs.add(cube);
            }
        }
        // 独立部件保留自己的碰撞箱和局部变换
        for (var child : bone.getChildren()) {
            if (!partBones.contains(child)) {
                bindBone(child, groups, partBones);
            }
        }
    }

    public SwitchAnimation getSwitchAnimation() {
        return switchAnimation;
    }

}

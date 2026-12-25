package org.ywzj.vehicle.vehicle.structure;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockBone;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

public class SwitchAnimation {

    private final BedrockAnimation animation;
    private final Map<Integer, Target> targets = new HashMap<>();
    private final float durationTicks;

    private record Target(BedrockBone bone, VehicleCubeGroup group) {}

    public SwitchAnimation(BedrockAnimation animation) {
        this.animation = animation;
        float duration = animation.getSpecifiedEndTimeS();
        this.durationTicks = (duration > 0 ? duration : animation.getEndTimeS()) * 20;
    }

    public void addBone(BedrockBone bone, VehicleCubeGroup group) {
        targets.put(bone.index, new Target(bone, group));
    }

    public SwitchAnimation copy(Map<VehicleCubeGroup, VehicleCubeGroup> groups) {
        var copy = new SwitchAnimation(animation);
        for (var target : targets.values()) {
            copy.addBone(target.bone, groups.get(target.group));
        }
        return copy;
    }

    public boolean ownsGroup(VehicleCubeGroup group) {
        for (var target : targets.values()) {
            if (target.group == group) {
                return true;
            }
        }
        return false;
    }

    public void savePreviousPose() {
        for (var target : targets.values()) {
            target.group.offsetO = target.group.offset;
            target.group.rotationO = target.group.rotation;
        }
    }

    public float getDurationTicks() {
        return durationTicks;
    }

    public void apply(float ticks) {
        for (var transform : animation.evaluate(ticks / 20).getBoneTransforms()) {
            var target = targets.get(transform.boneIndex());
            if (target == null) {
                continue;
            }
            // 与渲染一致，位移转为格，欧拉角叠加到初始姿态
            var offset = transform.translation();
            var rotation = transform.rotation().asEulerAngle();
            var base = target.bone.rotationInEuler;
            var group = target.group;
            group.offset = new Vec3(offset.x() / 16, offset.y() / 16, offset.z() / 16);
            group.rotation = new Quaternionf().rotationZYX(base.z + rotation.z(), base.y + rotation.y(), base.x + rotation.x());
        }
    }

}

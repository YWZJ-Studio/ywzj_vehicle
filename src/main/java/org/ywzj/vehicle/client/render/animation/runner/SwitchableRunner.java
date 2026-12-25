package org.ywzj.vehicle.client.render.animation.runner;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.maydaymemory.mae.basic.DummyPose;
import com.maydaymemory.mae.basic.Pose;
import com.maydaymemory.mae.control.runner.AnimationContext;
import com.maydaymemory.mae.control.runner.AnimationRunner;
import com.maydaymemory.mae.control.runner.PauseState;
import com.maydaymemory.mae.control.runner.PlayingState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.SwitchableUnit;

/**
 * 简单的 SwitchableRunner 管理器，用于管理门、起落架等可开关结构的动画 Runner
 */
public class SwitchableRunner {

    private final SwitchableUnit<?> unit;
    private AnimationRunner runner;
    private boolean lastState;
    private final boolean invert;

    public SwitchableRunner(SwitchableUnit<?> unit, BedrockAnimation animation, boolean invert) {
        this.unit = unit;
        this.invert = invert;
        this.lastState = unit.isOn();
        AnimationContext animContext = new AnimationContext(animation.getSpecifiedEndTimeS());
        runner = new AnimationRunner(animation, animContext);

        boolean effectiveState = unit.isOn();
        if (invert) {
            effectiveState = !effectiveState;
        }
        if (effectiveState) {
            animContext.setProgress(animation.getSpecifiedEndTimeS());
        } else {
            animContext.setProgress(0);
        }
        runner.setState(new PauseState());
    }

    public void setRunner(AnimationRunner runner) {
        this.runner = runner;
    }

    public void tick(float partialTick) {
        boolean followStructure = unit.getData().getSwitchAnimation() != null;
        if (runner != null) {
            if (followStructure) {
                // 结构动画按游戏刻推进，渲染只做帧间插值
                float progress = unit.getSwitchProgress(partialTick);
                var context = runner.getAnimationContext();
                context.setProgress((long) (context.getMaxProgress() * (invert ? 1 - progress : progress)));
            } else {
                runner.tick();
            }
        }
        if (unit.isOn() != lastState) {
            AbstractVehicle vehicle = unit.getVehicle();
            vehicle.level().playSound(LocalVehiclePlayer.instance.getPlayer(), vehicle.blockPosition(),
                    unit.isOn() ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS,
                    1f, 1f);
            lastState = unit.isOn();
            if (runner != null && !followStructure) {
                PlayingState playingState = new PlayingState(System::nanoTime, PauseState::new);
                playingState.setSpeed(unit.isOn() != invert ? 1.0f : -1.0f);
                runner.setState(playingState);
            }
        }
    }

    public Pose evaluate() {
        if (runner != null) {
            return runner.evaluate();
        }
        return DummyPose.INSTANCE;
    }

    public boolean isInvert() {
        return invert;
    }

}

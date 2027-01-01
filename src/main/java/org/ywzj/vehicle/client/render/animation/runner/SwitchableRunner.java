package org.ywzj.vehicle.client.render.animation.runner;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.maydaymemory.mae.basic.DummyPose;
import com.maydaymemory.mae.basic.Pose;
import com.maydaymemory.mae.control.runner.AnimationContext;
import com.maydaymemory.mae.control.runner.AnimationRunner;
import com.maydaymemory.mae.control.runner.PauseState;
import com.maydaymemory.mae.control.runner.PlayingState;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.SwitchableUnit;

/**
 * 简单的 SwitchableRunner 管理器，用于管理门、起落架等可开关结构的动画 Runner
 */
public class SwitchableRunner {

    private final SwitchableUnit<?> switchableUnit;
    private AnimationRunner runner;
    private boolean lastState;
    private final boolean invert;

    public SwitchableRunner(SwitchableUnit<?> switchableUnit, BedrockAnimation animation, boolean invert) {
        this.switchableUnit = switchableUnit;
        this.invert = invert;
        this.lastState = switchableUnit.isOn();
        AnimationContext animContext = new AnimationContext(animation.getSpecifiedEndTimeS());
        runner = new AnimationRunner(animation, animContext);

        boolean effectiveState = switchableUnit.isOn();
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
        boolean followStructure = switchableUnit.getData().getSwitchAnimation() != null;
        if (runner != null) {
            if (followStructure) {
                // 结构动画按游戏刻推进，渲染只做帧间插值
                float progress = switchableUnit.getSwitchProgress(partialTick);
                var context = runner.getAnimationContext();
                context.setProgress((long) (context.getMaxProgress() * (invert ? 1 - progress : progress)));
            } else {
                runner.tick();
            }
        }
        boolean open = switchableUnit.isOn();
        if (open != lastState) {
            SoundEvent sound = switchableUnit.getData().getSwitchSound(open);
            if (sound != null) {
                AbstractVehicle vehicle = switchableUnit.getVehicle();
                vehicle.level().playSound(LocalVehiclePlayer.instance.getPlayer(), vehicle.blockPosition(),
                        sound, SoundSource.PLAYERS, 1f, 1f);
            }
            lastState = open;
            if (runner != null && !followStructure) {
                PlayingState playingState = new PlayingState(System::nanoTime, PauseState::new);
                playingState.setSpeed(open != invert ? 1.0f : -1.0f);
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

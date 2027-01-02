package org.ywzj.vehicle.vehicle.part;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.maydaymemory.mae.control.runner.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.client.render.LateTranslucentRenderPass;
import org.ywzj.vehicle.client.render.ModRenderTypes;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.FixedWingVehicleDisplay;
import org.ywzj.vehicle.custom.part.data.SwitchableUnitData;
import org.ywzj.vehicle.custom.part.data.SwitchableUnitPojo;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

import static org.ywzj.vehicle.client.render.animation.util.PoseBlenders.BLENDER;

public class AfterburnerUnit extends SwitchableUnit<SwitchableUnitData> {

    private final Vec3 afterburnerOffset;
    private final float scale;
    private State state = State.IDLE;
    private boolean wasOn;
    private AnimationRunner currentRunner;
    private float xRot;
    private float yRot;
    private enum State { IDLE, STARTING, STARTING_REVERSING, SUSTAINING, CLOSING, CLOSING_REVERSING }

    public AfterburnerUnit(int index, AbstractVehicle vehicle, Vec3 afterburnerOffset, float scale) {
        super(index, vehicle, createData(index));
        this.afterburnerOffset = afterburnerOffset;
        this.scale = scale;
        this.setPivotOffset(afterburnerOffset);
    }

    private static SwitchableUnitData createData(int index) {
        SwitchableUnitPojo pojo = new SwitchableUnitPojo();
        pojo.id = "afterburner_" + index;
        pojo.name = "afterburner_" + index;
        pojo.isSeat = false;
        return new SwitchableUnitData(pojo);
    }

    @Nullable
    private FixedWingVehicleDisplay getFixedWingDisplay() {
        var displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(vehicle.getDisplayId());
        if (displayOptional.isPresent() && displayOptional.get() instanceof FixedWingVehicleDisplay fixedWingVehicleDisplay) {
            return fixedWingVehicleDisplay;
        }
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (vehicle.level().isClientSide()) {
            boolean on = isOn();
            if (on != wasOn) {
                if (on) {
                    transitionOn();
                } else {
                    transitionOff();
                }
                wasOn = on;
            }
            if (currentRunner != null && currentRunner.getAnimationContext().isEnd()) {
                if (state == State.STARTING) {
                    transitionToSustaining();
                } else if (state == State.STARTING_REVERSING) {
                    transitionToIdle();
                } else if (state == State.CLOSING) {
                    transitionToIdle();
                } else if (state == State.CLOSING_REVERSING) {
                    transitionToSustaining();
                }
            }
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(PoseStack pPoseStack, MultiBufferSource bufferSource, int pPackedLight, float partialTick) {
        FixedWingVehicleDisplay display = getFixedWingDisplay();
        if (display == null) {
            return;
        }
        BakedModelInstance afterburnerModel = display.getAfterburnerModel();
        ResourceLocation texture = display.getAfterburnerTexture();
        Map<String, BedrockAnimation> animMap = display.getAfterburnerAnimations();
        if (afterburnerModel == null || texture == null || animMap == null) {
            return;
        }
        if (currentRunner != null) {
            currentRunner.tick();
            afterburnerModel.applyPose(BLENDER.blend(afterburnerModel.getBindPose(), currentRunner.evaluate()));
        } else if (state == State.IDLE) {
            return;
        }
        pPoseStack.pushPose();
        try {
            pPoseStack.translate(afterburnerOffset.x, afterburnerOffset.y, afterburnerOffset.z);
            pPoseStack.scale(scale, scale, scale);
            pPoseStack.mulPose(Axis.YP.rotationDegrees(yRot));
            pPoseStack.mulPose(Axis.XP.rotationDegrees(xRot));
            afterburnerModel.renderToBuffer(pPoseStack, LateTranslucentRenderPass.getBufferSource(bufferSource),
                    ModRenderTypes.afterburner(texture, VertexFormat.Mode.QUADS),
                    ModRenderTypes.afterburner(texture, VertexFormat.Mode.TRIANGLES),
                    pPackedLight,
                    OverlayTexture.pack(0f, false));
        } finally {
            pPoseStack.popPose();
        }
    }

    private void transitionOn() {
        if (state == State.CLOSING) {
            playCurrentRunner(-1.0f);
            state = State.CLOSING_REVERSING;
        } else if (state == State.STARTING_REVERSING) {
            playCurrentRunner(1.0f);
            state = State.STARTING;
        } else {
            transitionToStarting();
        }
    }

    private void transitionOff() {
        if (state == State.STARTING) {
            playCurrentRunner(-1.0f);
            state = State.STARTING_REVERSING;
        } else if (state == State.CLOSING_REVERSING) {
            playCurrentRunner(1.0f);
            state = State.CLOSING;
        } else {
            transitionToClosing();
        }
    }

    private void playCurrentRunner(float speed) {
        if (currentRunner == null) {
            return;
        }
        PlayingState playingState = new PlayingState(System::nanoTime, StopState::new);
        playingState.setSpeed(speed);
        currentRunner.setState(playingState);
    }

    private void transitionToStarting() {
        FixedWingVehicleDisplay display = getFixedWingDisplay();
        if (display == null) {
            return;
        }
        Map<String, BedrockAnimation> animations = display.getAfterburnerAnimations();
        if (animations == null) {
            return;
        }
        BedrockAnimation animation = animations.get("afterburner_on");
        if (animation == null) {
            return;
        }
        currentRunner = new AnimationRunner(animation, new AnimationContext(animation.getSpecifiedEndTimeS()));
        currentRunner.setState(new PlayingState(System::nanoTime, StopState::new));
        state = State.STARTING;
    }

    private void transitionToSustaining() {
        FixedWingVehicleDisplay display = getFixedWingDisplay();
        if (display == null) {
            return;
        }
        Map<String, BedrockAnimation> animations = display.getAfterburnerAnimations();
        if (animations == null) {
            return;
        }
        BedrockAnimation animation = animations.get("afterburner_loop");
        if (animation == null) {
            return;
        }
        currentRunner = new AnimationRunner(animation, new AnimationContext(animation.getSpecifiedEndTimeS()));
        currentRunner.setState(new LoopingState(System::nanoTime));
        state = State.SUSTAINING;
    }

    private void transitionToClosing() {
        FixedWingVehicleDisplay display = getFixedWingDisplay();
        if (display == null) {
            return;
        }
        Map<String, BedrockAnimation> animations = display.getAfterburnerAnimations();
        if (animations == null) {
            return;
        }
        BedrockAnimation animation = animations.get("afterburner_off");
        if (animation == null) {
            return;
        }
        currentRunner = new AnimationRunner(animation, new AnimationContext(animation.getSpecifiedEndTimeS()));
        currentRunner.setState(new PlayingState(System::nanoTime, StopState::new));
        state = State.CLOSING;
    }

    private void transitionToIdle() {
        currentRunner = null;
        state = State.IDLE;
    }

    public float getXRot() {
        return xRot;
    }

    public void setXRot(float xRot) {
        this.xRot = xRot;
    }

    public float getYRot() {
        return yRot;
    }

    public void setYRot(float yRot) {
        this.yRot = yRot;
    }

    public List<OBB> getOBBs() {
        return List.of();
    }

    public List<VehicleCubeOBB> getPartCubeOBBs() {
        return List.of();
    }

}

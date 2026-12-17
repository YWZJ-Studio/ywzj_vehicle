package org.ywzj.vehicle.client.render.animation.context;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.maydaymemory.mae.basic.DummyPose;
import com.maydaymemory.mae.basic.Pose;
import org.ywzj.vehicle.client.render.animation.util.AnimationHandler;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.context.VehicleScriptContext;

public class VehicleContext<E extends AbstractVehicle, S extends VehicleScriptContext<?>> extends EntityContext<E, S> {

    private AnimationHandler eventAnimationHandler;

    public VehicleContext(E entity, S scriptContext) {
        super(entity, scriptContext);
    }

    @Override
    public void tick() {
        super.tick();
        if (eventAnimationHandler != null) {
            eventAnimationHandler.tick(this.events);
        }
    }

    public void setEventAnimationHandler(AnimationHandler eventAnimationHandler) {
        this.eventAnimationHandler = eventAnimationHandler;
        this.eventAnimationHandler.setSoundProcessor(this::processSounds);
    }

    public Pose getEventPose() {
        if (eventAnimationHandler != null) {
            return eventAnimationHandler.evaluate();
        }
        return DummyPose.INSTANCE;
    }

    public void setBoneVisible(String boneName, boolean visible) {
        BakedModelInstance vehicleModelInstance = entity.getVehicleModelInstance();
        BoneState boneState = vehicleModelInstance.getBone(boneName);
        if (boneState != null) {
            boneState.visible = visible;
        }
        BakedModelInstance cabinModelInstance = entity.getCabinModelInstance();
        if (cabinModelInstance != null) {
            boneState = cabinModelInstance.getBone(boneName);
            if (boneState != null) {
                boneState.visible = visible;
            }
        }
    }

    public void setBoneIlluminated(String boneName, boolean illuminated) {
        BakedModelInstance vehicleModelInstance = entity.getVehicleModelInstance();
        BoneState boneState = vehicleModelInstance.getBone(boneName);
        if (boneState != null) {
            boneState.illuminated = illuminated;
        }
        BakedModelInstance cabinModelInstance = entity.getCabinModelInstance();
        if (cabinModelInstance != null) {
            boneState = cabinModelInstance.getBone(boneName);
            if (boneState != null) {
                boneState.illuminated = illuminated;
            }
        }
    }

    public double thirdPersonDistance(float cameraXRot) {
        return entity.thirdPersonDistance(cameraXRot);
    }

    public long lastRenderTime() {
        return getEntity().lastRenderTime;
    }

}

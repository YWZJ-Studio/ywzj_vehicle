package org.ywzj.vehicle.entity;

import net.minecraft.core.PositionAndRotation;
import net.minecraft.world.entity.AbstractInterpolationHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionPath;

/** 位置跟随原版网络插值，三轴姿态仍由载具同步数据驱动。 */
public class VehicleInterpolationHandler extends AbstractInterpolationHandler {

    private final PositionAndRotation.Mutable target = new PositionAndRotation.Mutable();
    private int remainingSteps;

    public VehicleInterpolationHandler(Entity entity) {
        super(entity, 3);
    }

    @Override
    protected PositionAndRotation.Mutable interpolationData() {
        return target;
    }

    @Override
    protected void startInterpolating(PositionPath position, float yRot, float xRot) {
        target.set(position.endPosition(), yRot, xRot);
        remainingSteps = interpolationSteps;
    }

    @Override
    protected void doInterpolate() {
        entity.setPos(entity.position().lerp(target.position(), 1.0 / remainingSteps));
        remainingSteps--;
    }

    @Override
    public boolean hasActiveInterpolation() {
        return remainingSteps > 0;
    }

    @Override
    public void cancel() {
        remainingSteps = 0;
    }
}

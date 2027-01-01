package org.ywzj.vehicle.client.render.animation.context;

import org.ywzj.vehicle.entity.vehicle.WheeledVehicle;
import org.ywzj.vehicle.vehicle.context.WheeledVehicleContext;
import org.ywzj.vehicle.vehicle.part.SuspensionUnit;

public class ClientWheeledVehicleContext extends ClientVehicleContext<WheeledVehicle, WheeledVehicleContext> {

    private static final float AIRBORNE_WHEEL_DAMPING = 2f;
    private float wheelRollingSpeed = 0f;
    private float wheelRotation = 0f;
    private float steeringAngle;
    private float steeringInput;

    public ClientWheeledVehicleContext(WheeledVehicle vehicle) {
        super(vehicle, vehicle.createScriptContext());
    }

    @Override
    public void tick() {
        super.tick();
        this.advanceWheelRotation();
        this.updateSteeringAngle();
    }

    private void advanceWheelRotation() {
        long lastTime = this.lastRenderTime();
        if (lastTime == 0) {
            return;
        }
        float deltaTime = Math.max(0f, Math.min((scriptContext.currentTimeMillis() - lastTime) / 1000f, 0.1f));
        boolean grounded = entity.hasSuspension()
                ? entity.getSuspensionUnits().stream().anyMatch(SuspensionUnit::isGrounded)
                : entity.onGround();
        float distance;
        if (grounded) {
            wheelRollingSpeed = scriptContext.getForwardSpeed();
            distance = wheelRollingSpeed * deltaTime * 20;
        } else {
            float previousSpeed = wheelRollingSpeed;
            wheelRollingSpeed *= (float) Math.exp(-AIRBORNE_WHEEL_DAMPING * deltaTime);
            distance = (previousSpeed - wheelRollingSpeed) / AIRBORNE_WHEEL_DAMPING * 20;
        }
        wheelRotation += distance * 360f;
    }

    private void updateSteeringAngle() {
        float turn = scriptContext.getTurnAngle();
        steeringAngle = -entity.getSteeringAngle(turn);
        steeringInput = -entity.getSteeringInput(turn);
    }

    /**
     * 获取轮胎旋转角度（用于驱动轮）
     * @param radius 轮胎半径
     * @return 旋转角度（度）
     */
    public float getWheelDegrees(float radius) {
        // 根据半径调整累积的旋转角度
        float circumference = (float) (2 * Math.PI * radius);
        return (wheelRotation / circumference) % 360f;
    }

    /**
     * 获取累积的轮胎旋转角度
     */
    public float getWheelRotation() {
        return wheelRotation;
    }

    /**
     * 前轮实际转角（度）
     */
    public float getSteeringAngle() {
        return steeringAngle;
    }

    /**
     * 归一化的转向输入
     */
    public float getSteeringInput() {
        return steeringInput;
    }

    @Override
    public float getBindingValue(String source, Float param) {
        float paramValue = param != null ? param : 0f;
        return switch (source) {
            case "wheel_rotation" -> getWheelDegrees(paramValue);
            case "steering_angle" -> getSteeringAngle();
            case "steering_input" -> getSteeringInput();
            case "tire_slip" -> entity.getTireSlip();
            default -> super.getBindingValue(source, param);
        };
    }

}

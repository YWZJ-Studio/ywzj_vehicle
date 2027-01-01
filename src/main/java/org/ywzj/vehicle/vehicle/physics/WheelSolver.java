package org.ywzj.vehicle.vehicle.physics;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.vehicle.pojo.WheelHandlingInfo;

public class WheelSolver {

    private static final int SUBSTEPS = 4;
    private static final double DT = 1.0 / SUBSTEPS;
    private static final double MIN_SPEED = 0.18;
    private static final double TIRE_RESPONSE = DT / (DT + 0.05 * PhysicsHelper.TICKS_PER_SECOND);
    private static final float TIRE_STIFFNESS = 1.25f;
    private static final float SLIDE_GRIP = 0.58f;
    private static final float COUNTER_RATE = 2.8f;
    private final WheelHandlingInfo handling;
    private final double halfWheelbase;
    private final double steeringRatio;
    private final double yawResponse;
    private final double stopResponse;
    private final Axle front = new Axle(12);
    private final Axle rear = new Axle(11);
    private float rearGrip = 1;
    public double frontContact;
    public double rearContact;
    public double yawVelocity;
    public float yaw;
    public float skid;

    public WheelSolver(WheelHandlingInfo handling, double wheelbase, double depth, double width) {
        this.handling = handling;
        this.halfWheelbase = wheelbase * 0.5;
        this.steeringRatio = wheelbase / depth;
        // 按车身长宽估算偏航惯量，轮胎力已除以整车质量
        this.yawResponse = halfWheelbase * 12 / (depth * depth + width * width);
        // 限制两轴合力，避免低速刹停时反向滑动
        this.stopResponse = 0.5 / (DT * Math.max(1, halfWheelbase * yawResponse));
    }

    public double steeringAngle(double steer, double speedRatio) {
        return Math.atan(steeringRatio * steer * Mth.lerp(speedRatio, 1, handling.highSpeedSteer));
    }

    public double counterSteerRate(double forward, double lateral) {
        double slip = rear.slip(forward, lateral - yawVelocity * halfWheelbase);
        return Mth.lerp(smooth((Math.abs(slip) - 0.4) / 0.6), 1, COUNTER_RATE);
    }

    public Vec3 solve(Vec3 velocity, double steer, double speedRatio, double drive,
                      double brake, boolean handbrake, float impactSlip) {
        double speedSqr = velocity.horizontalDistanceSqr();
        boolean locked = handbrake && rearContact > 0 && speedSqr > 0.04;
        float recoveryTicks = Math.max(1, handling.recovery * PhysicsHelper.TICKS_PER_SECOND);
        rearGrip = Mth.approach(rearGrip, locked ? handling.handbrakeGrip : 1,
                (1 - handling.handbrakeGrip) / (locked ? 2 : recoveryTicks));
        skid = 0;
        if (speedSqr == 0 && drive == 0 && Math.abs(yawVelocity) < 1.0E-6) {
            yawVelocity = 0;
            front.force = rear.force = 0;
            return velocity;
        }

        double angle = steeringAngle(steer, speedRatio);
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        double frontPeak = handling.frontPeak * frontContact / PhysicsHelper.TICKS_PER_SECOND_SQUARED;
        double rearPeak = handling.rearPeak * rearContact / PhysicsHelper.TICKS_PER_SECOND_SQUARED;
        double damping = handling.yawDamping / PhysicsHelper.TICKS_PER_SECOND;
        double speedFactor = smooth((Math.sqrt(speedSqr) - 0.1) / 0.25);
        // 低速、腾空、撞击和拉手刹时减弱稳定辅助
        double stability = handling.stability * speedFactor * Math.min(frontContact, rearContact)
                * (1 - impactSlip) * (0.5 + 0.5 * rearGrip);
        // 高速大舵量时允许漂移，降速或收舵时加强回正
        double centering = Mth.lerp(Math.abs(steer) * speedRatio, 24, 4);
        double x = velocity.x;
        double z = velocity.z;
        for (int i = 0; i < SUBSTEPS; i++) {
            double radians = Math.toRadians(yaw);
            double sinYaw = Math.sin(radians);
            double cosYaw = Math.cos(radians);
            double forward = z * cosYaw - x * sinYaw;
            double lateral = -x * cosYaw - z * sinYaw;
            // 前轮随方向盘转动，后轮沿车身纵轴
            double frontLateral = lateral + yawVelocity * halfWheelbase;
            double frontForward = forward * cos + frontLateral * sin;
            double frontSlip = frontLateral * cos - forward * sin;
            double rearLateral = lateral - yawVelocity * halfWheelbase;
            double frontRatio = front.slip(frontForward, frontSlip);
            double rearRatio = rear.slip(forward, rearLateral);
            double frontDrive;
            double rearDrive;
            if (brake > 0) {
                frontDrive = handbrake ? 0 : clampForce(-frontForward * stopResponse, Math.min(brake * 0.5, frontPeak));
                rearDrive = clampForce(-forward * stopResponse, Math.min(handbrake ? brake : brake * 0.5, rearPeak));
            } else {
                // 后轮过峰后继续让出抓地力，避免弯中掉速补油加剧甩尾
                double demand = smooth(Math.max(Math.abs(steer), Math.abs(rearRatio)));
                double limit = Mth.lerp(demand, 1, handling.cornerDriveLimit);
                double reserve = smooth((Math.abs(rearRatio) - 1) * 0.5);
                frontDrive = clampForce(drive * (1 - handling.rearDriveShare), frontPeak * limit);
                rearDrive = clampForce(drive * handling.rearDriveShare, rearPeak * limit * (1 - 0.1 * reserve));
            }

            double frontSide = front.sideForce(frontRatio, frontSlip, frontPeak, frontDrive) * (1 - impactSlip);
            double rearSide = rear.sideForce(rearRatio, rearLateral, rearPeak, rearDrive) * rearGrip * (1 - impactSlip);
            double frontForce = frontSide * cos + frontDrive * sin;
            double longitudinal = frontDrive * cos - frontSide * sin + rearDrive;
            double transverse = frontForce + rearSide;
            x -= (longitudinal * sinYaw + transverse * cosYaw) * DT;
            z += (longitudinal * cosYaw - transverse * sinYaw) * DT;

            // 两轴侧向力之差产生偏航，后轮接近抓地极限时逐渐介入回正
            double assist = stability * smooth(Math.abs(rearRatio) - 0.5);
            double torque = (frontForce - rearSide) * yawResponse - damping * yawVelocity;
            if (assist > 0) {
                torque -= assist * yawCorrection(forward, lateral, longitudinal, transverse, centering);
            }
            yawVelocity += torque * DT;
            yawVelocity = Mth.clamp(yawVelocity, -0.28, 0.28);
            yaw += (float) Math.toDegrees(yawVelocity * DT);

            double slipLevel = Math.max(Math.abs(frontRatio) * frontContact, Math.abs(rearRatio) * rearContact);
            skid = (float) Math.max(skid, smooth(slipLevel - 0.7));
        }
        if (locked) skid = Math.max(skid, 1 - rearGrip);
        skid *= speedFactor;
        return new Vec3(x, velocity.y, z);
    }

    private double yawCorrection(double forward, double lateral, double longitudinal, double transverse, double centering) {
        // 车头比行驶方向转得快时抑制甩尾，两者同步转弯时只修正侧滑角
        double speedSqr = Math.max(MIN_SPEED * MIN_SPEED, forward * forward + lateral * lateral);
        double courseRate = (forward * transverse - lateral * longitudinal) / speedSqr;
        double slip = -lateral * forward / speedSqr;
        return centering * slip / PhysicsHelper.TICKS_PER_SECOND_SQUARED
                + 8 * (yawVelocity - courseRate) / PhysicsHelper.TICKS_PER_SECOND;
    }

    private class Axle {

        private final double peakAngle;
        private double force;

        private Axle(double peakAngle) {
            this.peakAngle = Math.toRadians(peakAngle);
        }

        // 以峰值侧偏角为单位，正负表示侧滑方向
        private double slip(double forward, double lateral) {
            return Math.atan2(lateral, Math.max(MIN_SPEED, Math.abs(forward))) / peakAngle;
        }

        private double sideForce(double ratio, double lateral, double peak, double drive) {
            // 峰值两侧斜率均为零，峰前由刚度控制，峰后平滑过渡到滑动抓地
            double t = Math.abs(ratio);
            double grip = t < 1 ? smooth(t) + TIRE_STIFFNESS * t * (1 - t) * (1 - t)
                    : Mth.lerp(smooth((t - 1) * 0.5), 1, SLIDE_GRIP);
            // 侧向力逐渐建立，不能越过摩擦圆，也不能顺着侧滑方向推车
            double available = Math.sqrt(Math.max(0, peak * peak - drive * drive));
            double target = -Math.copySign(available * grip, lateral);
            if (force * lateral > 0) force = 0;
            force = Mth.lerp(TIRE_RESPONSE, force, target);
            force = clampForce(force, Math.min(available, Math.abs(lateral) * stopResponse));
            return force;
        }
    }

    private static double smooth(double value) {
        double t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double clampForce(double force, double limit) {
        return Mth.clamp(force, -limit, limit);
    }

}

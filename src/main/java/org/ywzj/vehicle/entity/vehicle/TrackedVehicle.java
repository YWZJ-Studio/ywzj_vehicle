package org.ywzj.vehicle.entity.vehicle;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.api.animation.IAnimationEntity;
import org.ywzj.vehicle.api.animation.IAnimationInstance;
import org.ywzj.vehicle.audio.VehicleSound;
import org.ywzj.vehicle.client.render.animation.context.ClientTrackedVehicleContext;
import org.ywzj.vehicle.client.render.animation.context.TrackAnimationInstance;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.TrackedVehicleDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.util.ParticleUtil;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.context.TrackedVehicleContext;
import org.ywzj.vehicle.vehicle.part.TrackUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;
import org.ywzj.vehicle.vehicle.pojo.TrackHandlingInfo;

import java.util.List;
import java.util.Optional;

public class TrackedVehicle extends AbstractVehicle implements IAnimationEntity<TrackedVehicle, ClientTrackedVehicleContext> {

    public static final EntityDataAccessor<Float> FORWARD_SPEED = SynchedEntityData.defineId(TrackedVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> TURN_SPEED = SynchedEntityData.defineId(TrackedVehicle.class, EntityDataSerializers.FLOAT);
    public float brakeForce = 8000f;
    public float forwardForce = 6000f;
    public float backwardForce = 6000f;
    public float maxSpeedForward = 0.5f;
    public float maxSpeedBackward = 0.2f;
    public boolean dualFlow = true;
    public float turnAcceleration = 1f;
    public float maxTurn = 2f;
    public float trackSize = 0.3f;
    public TrackHandlingInfo handling = new TrackHandlingInfo();
    private float trackContact;
    private double trackGauge;
    private Vec3 trackMidpoint;
    private Vec3 lastSingleFlowDrive = Vec3.ZERO;
    public double trackLength;
    private VehicleSound engineStartSoundInstance;
    private VehicleSound engineIdleSoundInstance;
    private VehicleSound engineRunSoundInstance;
    private VehicleSound trackRunSoundInstance;
    private TrackAnimationInstance trackAnimationInstance;
    private IAnimationInstance<ClientTrackedVehicleContext> animationInstance;

    private record Drive(float target, float step, float drag) {

        float apply(float speed) {
            if (target != 0 && Math.abs(speed) >= Math.abs(target)) {
                return speed;
            }
            return Mth.approach(speed, target, step);
        }

        Vec3 movement(Vec3 travel, double verticalSpeed) {
            if (drag > 0) {
                travel = travel.add(travel.normalize().scale(drag));
            }
            return new Vec3(travel.x, verticalSpeed, travel.z);
        }

    }

    public TrackedVehicle(EntityType<? extends AbstractVehicle> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    @Override
    public TrackedVehicleContext createScriptContext() {
        return new TrackedVehicleContext(this);
    }

    @Override
    public IAnimationInstance<ClientTrackedVehicleContext> getAnimationInstance() {
        return animationInstance;
    }

    @Override
    public void initDisplayData(VehicleDisplay<?, ?> display) {
        super.initDisplayData(display);
        if (display instanceof TrackedVehicleDisplay trackedVehicleDisplay) {
            this.animationInstance = trackedVehicleDisplay.createAnimationInstance(this);
            var trackConfig = trackedVehicleDisplay.getTrackConfig();
            var leftTrackAnimation = trackedVehicleDisplay.getLeftTrackAnimation();
            var rightTrackAnimation = trackedVehicleDisplay.getRightTrackAnimation();
            if (animationInstance != null && trackConfig != null
                    && leftTrackAnimation != null && rightTrackAnimation != null) {
                TrackAnimationInstance instance = new TrackAnimationInstance(leftTrackAnimation, rightTrackAnimation);
                instance.setTrackWidth(trackConfig.trackWidth);
                instance.setModuleLength(trackConfig.moduleLength);
                this.animationInstance.getContext().setTrackAnimationInstance(instance);
            }
        }
    }

    public void initTrackPivots() {
        AABB left = null;
        AABB right = null;
        for (var part : getPartUnits()) {
            if (part instanceof TrackUnit track) {
                for (var path : track.getData().getTrackDefinitions()) {
                    if (path.points().isEmpty()) {
                        continue;
                    }
                    Vec3 first = path.points().get(0);
                    AABB bounds = new AABB(first, first);
                    for (Vec3 point : path.points()) {
                        bounds = bounds.minmax(new AABB(point, point));
                    }
                    if (bounds.getCenter().x > 0) {
                        left = left == null ? bounds : left.minmax(bounds);
                    } else {
                        right = right == null ? bounds : right.minmax(bounds);
                    }
                }
            }
        }
        double halfWidth = mainCubeOBB.obb().extents().x;
        Vec3 leftPivot = left == null ? centerOffset.add(halfWidth, 0, 0) : left.getCenter();
        Vec3 rightPivot = right == null ? centerOffset.add(-halfWidth, 0, 0) : right.getCenter();
        trackGauge = leftPivot.x - rightPivot.x;
        trackMidpoint = leftPivot.add(rightPivot).scale(0.5).subtract(centerOffset);
    }

    public float innerTrackBrake(float turnSpeed) {
        return maxTurn > 0 ? Math.min(Math.abs(turnSpeed) / maxTurn, 1f) : 0f;
    }

    public float getForwardSpeed() {
        return this.entityData.get(FORWARD_SPEED);
    }

    public float getTurnSpeed() {
        return this.entityData.get(TURN_SPEED);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(FORWARD_SPEED, 0f);
        this.entityData.define(TURN_SPEED, 0f);
    }

    @Override
    public void shoot(int partUnitIndex, int weaponIndex, List<AimContext> aimContexts, @Nullable LivingEntity operator) {
        if (partUnits.get(partUnitIndex) instanceof WeaponUnit weaponUnit) {
            weaponUnit.shoot(weaponIndex, aimContexts, operator);
        }
    }

    public SoundEvent getTrackRunSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("track_run")).orElse(null);
    }

    @Override
    protected void tickPhysics(Vec3 appliedForce) {
        super.tickPhysics(appliedForce);
        if (hasSuspension()) {
            int grounded = 0;
            for (var suspension : suspensionUnits) {
                if (suspension.isGrounded()) grounded++;
            }
            trackContact = (float) grounded / suspensionUnits.size();
        } else {
            trackContact = onGround() ? 1 : 0;
        }
        if (trackContact == 0 && canWade && isInWater()) {
            trackContact = 1;
        }
    }

    @Override
    protected Vec3 tickMove() {
        var controlUnit = getDriverControlUnit();
        if (getDriver() == null) {
            controlUnit.reset();
        }

        Vec3 velocity = getDeltaMovement();
        if (!hasPower() || trackContact == 0 || physicsEngine.physicsInfo.mass <= 0) {
            lastSingleFlowDrive = Vec3.ZERO;
            Vec3 direction = VectorUtil.rotToVec(getXRot(), getYRot());
            entityData.set(FORWARD_SPEED, (float) velocity.dot(direction));
            entityData.set(TURN_SPEED, 0f);
            return Vec3.ZERO;
        }

        float powerScale = getSuspensionPowerScale();
        int steering = (controlUnit.right ? 1 : 0) - (controlUnit.left ? 1 : 0);
        float turnSpeed = Mth.approach(getTurnSpeed(), steering * maxTurn * powerScale, turnAcceleration * powerScale);
        Vec3 heading = VectorUtil.rotToVec(0, getYRot());
        // 履带只改变驱动方向，外力造成的侧滑由接地摩擦消除
        Vec3 slide = physicsEngine.getSlideVelocity(velocity);
        Vec3 lateral = Vec3.ZERO;
        if (slide != Vec3.ZERO) {
            lateral = slide.subtract(heading.scale(slide.dot(heading)));
            velocity = velocity.subtract(lateral);
        }
        Vec3 movement = dualFlow ? moveDualFlow(velocity, heading, steering, powerScale, turnSpeed)
                : moveSingleFlow(velocity, heading, steering, powerScale, turnSpeed);
        setDeltaMovement(applyTraction(velocity, movement).add(lateral));
        return Vec3.ZERO;
    }

    private Drive trackDrive(float speed, int steering, float powerScale, float pivotSpeed) {
        var controlUnit = getDriverControlUnit();
        float target = 0;
        if (controlUnit.holdGear) {
            target = manualTargetSpeed(maxSpeedForward, maxSpeedBackward);
        } else if (controlUnit.forward != controlUnit.backward) {
            target = controlUnit.forward ? maxSpeedForward : -maxSpeedBackward;
        } else if (steering != 0 && speed >= 0) {
            target = Math.min(maxSpeedForward, pivotSpeed);
        }

        var physics = physicsEngine.physicsInfo;
        float perNewton = (float) PhysicsHelper.accelerationPerTick(1, physics.mass);
        boolean stopForPivot = dualFlow && target == 0 && steering != 0 && speed < 0;
        if (speed * target < 0 || stopForPivot) {
            return new Drive(0, brakeForce * perNewton, 0);
        }
        if (target == 0) {
            return new Drive(0, 0, 0);
        }
        float force = (target > 0 ? forwardForce : backwardForce) * powerScale;
        float drag = onGround() ? Math.min(force, physics.friction) * perNewton : 0;
        float excess = Math.max(0, Math.abs(speed) - Math.abs(target));
        return new Drive(target, force * perNewton - drag, Math.max(0, drag - excess));
    }

    private Vec3 applyTraction(Vec3 velocity, Vec3 movement) {
        double grip = handling.peak * trackContact / PhysicsHelper.TICKS_PER_SECOND_SQUARED;
        Vec3 change = movement.subtract(velocity);
        double demand = change.length();
        if (demand <= grip) {
            return movement;
        }
        if (grip <= 0) {
            return velocity;
        }
        double slip = Math.min(1, demand / grip - 1);
        double available = grip * Mth.lerp(slip, 1, handling.slideGrip);
        return velocity.add(change.scale(available / demand));
    }

    private Vec3 moveDualFlow(Vec3 velocity, Vec3 heading, int steering, float powerScale, float turnSpeed) {
        Vec3 direction = VectorUtil.rotToVec(getXRot(), getYRot());
        float previousForwardSpeed = (float) velocity.dot(direction);
        Drive drive = trackDrive(previousForwardSpeed, steering, powerScale, 0);
        float forwardSpeed = drive.apply(previousForwardSpeed);
        // 转向幅度应用于车身朝向
        float yawStep = forwardSpeed < 0 ? -turnSpeed : turnSpeed;
        float speedRatio = maxSpeedForward > 0 ? Mth.clamp(Math.abs(forwardSpeed) / maxSpeedForward, 0, 1) : 0;
        setYRot(getYRot() + yawStep * (1 + speedRatio / 5));
        if (turnSpeed != 0) {
            forwardSpeed *= 0.98f;
        }

        // 轴向加速
        velocity = velocity.add(direction.scale(forwardSpeed - previousForwardSpeed));
        // 水平转向
        double horizontalSpeed = velocity.dot(heading);
        Vec3 newHeading = VectorUtil.rotToVec(0, getYRot());
        entityData.set(FORWARD_SPEED, forwardSpeed);
        entityData.set(TURN_SPEED, turnSpeed);
        return drive.movement(newHeading.scale(horizontalSpeed), velocity.y);
    }

    private Vec3 moveSingleFlow(Vec3 velocity, Vec3 heading, int steering, float powerScale, float turnSpeed) {
        // 旋转中心与两履带中点可能不重合。用物理结算后保留的位移比例还原履带均速。
        double previousDistanceSqr = lastSingleFlowDrive.horizontalDistanceSqr();
        float meanSpeed = previousDistanceSqr > 1.0E-10
                ? (float) (getForwardSpeed() * velocity.dot(lastSingleFlowDrive) / previousDistanceSqr)
                : (float) velocity.dot(heading);
        float turn = powerScale > 0 && trackGauge > 1.0E-5 ? turnSpeed : 0;
        float maxDifference = (float) (Math.toRadians(maxTurn * powerScale) * trackGauge);
        Drive drive = trackDrive(meanSpeed, steering, powerScale, turn != 0 ? maxDifference : 0);
        float outerSpeed = drive.apply(meanSpeed / (1 - 0.5f * innerTrackBrake(getTurnSpeed())));
        float maxMeanSpeed = Math.abs(drive.apply(meanSpeed));
        // 高速时限制履带速差，保证实际偏航和动画使用同一个制动比例
        float brake = innerTrackBrake(turn);
        if (outerSpeed != 0) {
            brake = Math.min(brake, maxDifference / Math.abs(outerSpeed));
        }
        float meanRatio = 1 - 0.5f * brake;
        // 松开内侧制动或反打方向时，车体只能按可用驱动力恢复速度
        meanSpeed = Mth.clamp(outerSpeed * meanRatio, -maxMeanSpeed, maxMeanSpeed);
        outerSpeed = meanSpeed / meanRatio;
        double yaw = brake > 0 ? Math.signum(turn) * outerSpeed * brake / trackGauge : 0;
        float yawDegrees = (float) Math.toDegrees(yaw);
        Vec3 travel = heading.scale(meanSpeed);
        if (yaw != 0) {
            Vec3 offset = relativeRotDirection(trackMidpoint, false);
            // 均速给出中点弧长，换成弦位移，再扣除中点绕实体原点的偏移
            double halfYaw = yaw * 0.5;
            Vec3 chord = VectorUtil.rotToVec(0, getYRot() + yawDegrees * 0.5f)
                    .scale(meanSpeed * Math.sin(halfYaw) / halfYaw);
            travel = chord.add(offset.subtract(offset.yRot((float) -yaw)));
            setYRot(getYRot() + yawDegrees);
        }
        entityData.set(FORWARD_SPEED, meanSpeed);
        entityData.set(TURN_SPEED, Math.signum(turn) * brake * maxTurn);
        lastSingleFlowDrive = travel;
        return drive.movement(travel, velocity.y);
    }

    @Override
    protected void tickEngineSpeed() {
        var controlUnit = getDriverControlUnit();
        super.tickEngineSpeed();
        float engineSpeed = getEngineSpeed();
        boolean forward = controlUnit.holdGear ? getGear() > 0 : controlUnit.forward;
        boolean backward = controlUnit.holdGear ? getGear() < 0 : controlUnit.backward;
        if (forward || backward || controlUnit.left || controlUnit.right) {
            if (hasPower()) {
                Vec3 velocity = getDeltaMovement();
                Vec3 vehicleDirection = getLookAngle();
                float angle = (float) Math.toDegrees(VectorUtil.angleBetween(velocity, vehicleDirection));
                if ((angle < 90 && forward) || (angle > 90 && backward)) {
                    setEngineSpeed(Mth.clamp(engineSpeed + 1, 0, driveEngineSpeedLimit()));
                } else if (controlUnit.left || controlUnit.right) {
                    setEngineSpeed(Mth.clamp(engineSpeed + 2, 0, driveEngineSpeedLimit()));
                } else {
                    setEngineSpeed(Mth.clamp(engineSpeed - 2, 0, 100));
                }
            }
        } else {
            if (engineSpeed > 60) {
                setEngineSpeed(Mth.clamp(engineSpeed - 2, 0, 100));
            }
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void tickSound() {
        super.tickSound();
        Vec3 forwardDirection = new Vec3(axes()[2]);
        Vec3 velocity = getDeltaMovement();
        double speed = Math.abs(velocity.dot(forwardDirection));
        if (speed > 0.01) {
            if (trackRunSoundInstance == null) {
                SoundEvent trackRunSound = getTrackRunSound();
                if (trackRunSound != null) {
                    trackRunSoundInstance = new VehicleSound(trackRunSound, 1f, viewInfo.soundDistance, 1f, true, 50, true, true, this.getId());
                    trackRunSoundInstance.play();
                }
            } else {
                trackRunSoundInstance.setPitch((float) (maxSpeedForward - speed) / maxSpeedForward * 0.3f + 0.8f);
            }
        } else if (trackRunSoundInstance != null) {
            trackRunSoundInstance.stop();
            trackRunSoundInstance = null;
        }
        if (getPower() == 5 && isEngineOn() && engineStartSoundInstance == null) {
            SoundEvent engineStartSound = getEngineStartSound();
            if (engineStartSound != null) {
                engineStartSoundInstance = new VehicleSound(engineStartSound, 1f, viewInfo.soundDistance, 1f, false, 50, true, true, this.getId());
                engineStartSoundInstance.play();
            }
        } else if (engineStartSoundInstance != null && (!isEngineOn() || getPower() == 0)) {
            engineStartSoundInstance.stop();
            engineStartSoundInstance = null;
        }
        if (!hasPower()) {
            if (engineIdleSoundInstance != null) {
                engineIdleSoundInstance.stop();
                engineIdleSoundInstance = null;
            }
            if (engineRunSoundInstance != null) {
                engineRunSoundInstance.stop();
                engineRunSoundInstance = null;
            }
            return;
        }
        float engineSpeed = getEngineSpeed();
        if (engineSpeed <= 60) {
            if (engineRunSoundInstance != null) {
                engineRunSoundInstance.stop();
                engineRunSoundInstance = null;
            }
            if (engineIdleSoundInstance == null) {
                SoundEvent engineIdleSound = getEngineIdleSound();
                if (engineIdleSound != null) {
                    engineIdleSoundInstance = new VehicleSound(engineIdleSound, 1f, viewInfo.soundDistance, 1f, true, 50, true, true, this.getId());
                    engineIdleSoundInstance.play();
                }
            }
        } else {
            if (engineIdleSoundInstance != null) {
                engineIdleSoundInstance.stop();
                engineIdleSoundInstance = null;
            }
            if (engineRunSoundInstance == null) {
                SoundEvent engineRunSound = getEngineRunSound();
                if (engineRunSound != null) {
                    engineRunSoundInstance = new VehicleSound(engineRunSound, 1f, viewInfo.soundDistance, 1f, true, 50, true, true, this.getId());
                    engineRunSoundInstance.play();
                }
            } else {
                engineRunSoundInstance.setPitch((engineSpeed - 60) / 40 * 0.3f + 0.8f);
            }
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void tickParticle() {
        super.tickParticle();
        // 履带印
        trackLength += getDeltaMovement().length();
        if (trackLength >= 1) {
            trackLength = 0;
            if (hasSuspension()) {
                ParticleUtil.spawnSuspensionTracks(this);
            } else {
                Vec3 trackLeftPos = relativeRotPos(position().add(mainCubeOBB.obb().extents().x, 0, -mainCubeOBB.obb().extents().z), false);
                Vec3 trackRightPos = relativeRotPos(position().add(-mainCubeOBB.obb().extents().x, 0, -mainCubeOBB.obb().extents().z), false);
                ParticleUtil.spawnTracks(level(), trackSize, getYRot(), trackLeftPos, trackRightPos);
            }
        }
        // 扬尘
        if (level().isClientSide() && (getDeltaMovement().horizontalDistanceSqr() > 0.01 || getTurnSpeed() != 0)) {
            if (hasSuspension()) {
                ParticleUtil.spawnSuspensionDust(this);
            } else {
                Vec3 trackLeftPos = relativeRotPos(position().add(mainCubeOBB.obb().extents().x, 0, -mainCubeOBB.obb().extents().z), false);
                Vec3 trackRightPos = relativeRotPos(position().add(-mainCubeOBB.obb().extents().x, 0, -mainCubeOBB.obb().extents().z), false);
                ParticleUtil.spawnTrackDust(this, trackLeftPos, trackRightPos);
            }
        }
        // 引擎烟
        if (hasPower()) {
            double velocity = Math.abs(entityData.get(FORWARD_SPEED)) + Math.abs(entityData.get(TURN_SPEED));
            if (engineParticleTick > (maxSpeedForward * 0.5 - velocity) / maxSpeedForward * 10) {
                ParticleUtil.spawnEngineSmoke(this, getLookAngle().normalize().scale(-0.2),
                        (int) Math.ceil(velocity / 16 + 1), 20, 0.3f, 0.4f);
                engineParticleTick = 0;
            } else {
                engineParticleTick += 1;
            }
        }
    }

    /**
     * 获取履带动画实例
     */
    @Nullable
    @OnlyIn(Dist.CLIENT)
    public TrackAnimationInstance getTrackAnimationInstance() {
        return trackAnimationInstance;
    }

    @OnlyIn(Dist.CLIENT)
    public void setTrackAnimationInstance(TrackAnimationInstance trackAnimationInstance) {
        this.trackAnimationInstance = trackAnimationInstance;
    }

}

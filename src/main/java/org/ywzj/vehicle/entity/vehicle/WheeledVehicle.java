package org.ywzj.vehicle.entity.vehicle;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.all.AllSounds;
import org.ywzj.vehicle.api.animation.IAnimationEntity;
import org.ywzj.vehicle.api.animation.IAnimationInstance;
import org.ywzj.vehicle.audio.VehicleSound;
import org.ywzj.vehicle.client.render.animation.context.ClientWheeledVehicleContext;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.client.resource.vehicle.WheeledVehicleDisplay;
import org.ywzj.vehicle.util.ParticleUtil;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.context.WheeledVehicleContext;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.physics.WheelSolver;
import org.ywzj.vehicle.vehicle.pojo.AimContext;
import org.ywzj.vehicle.vehicle.pojo.WheelHandlingInfo;

import java.util.List;

public class WheeledVehicle extends AbstractVehicle implements IAnimationEntity<WheeledVehicle, ClientWheeledVehicleContext> {

    public static final EntityDataAccessor<Float> FORWARD_SPEED = SynchedEntityData.defineId(WheeledVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> TURN_ANGLE = SynchedEntityData.defineId(WheeledVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> TIRE_SLIP = SynchedEntityData.defineId(WheeledVehicle.class, EntityDataSerializers.BYTE);
    public float brakeForce = 10000f;
    public float forwardForce = 4000f;
    public float backwardForce = 4000f;
    public float maxSpeedForward = 0.5f;
    public float maxSpeedBackward = 0.2f;
    public float turnStep = 0.1f;
    public float maxTurn = 2f;
    public float trackSize = 0.1f;
    public float turnAngle;
    public float turnAngleO;
    public float wheelRotation;
    public double trackLength;
    public long lastRenderTime;
    private WheelSolver wheels;
    private double axleCenter;
    private VehicleSound engineStartSoundInstance;
    private VehicleSound engineIdleSoundInstance;
    private VehicleSound engineRunSoundInstance;
    private VehicleSound tireSquealSoundInstance;
    private int tireSlipTicks;
    private IAnimationInstance<ClientWheeledVehicleContext> animationInstance;

    public WheeledVehicle(EntityType<? extends AbstractVehicle> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    public void initWheels(WheelHandlingInfo handling) {
        double front = Double.NEGATIVE_INFINITY;
        double rear = Double.POSITIVE_INFINITY;
        for (var suspension : suspensionUnits) {
            double z = suspension.getPivotOffset().z;
            front = Math.max(front, z);
            rear = Math.min(rear, z);
        }
        // 多轴车按最前、最后的悬挂估算轴距
        double depth = Math.max(0.1, mainCubeOBB.depth);
        double wheelbase = front - rear;
        axleCenter = wheelbase > 0.01 ? (front + rear) * 0.5 : 0;
        wheels = new WheelSolver(handling, wheelbase > 0.01 ? wheelbase : depth * 0.6, depth, mainCubeOBB.width);
    }

    @Override
    public WheeledVehicleContext createScriptContext() {
        return new WheeledVehicleContext(this);
    }

    @Override
    public IAnimationInstance<ClientWheeledVehicleContext> getAnimationInstance() {
        return animationInstance;
    }

    @Override
    public void initDisplayData(VehicleDisplay<?, ?> display) {
        super.initDisplayData(display);
        if (display instanceof WheeledVehicleDisplay wheeledVehicleDisplay) {
            this.animationInstance = wheeledVehicleDisplay.createAnimationInstance(this);
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(FORWARD_SPEED, 0f);
        this.entityData.define(TURN_ANGLE, 0f);
        this.entityData.define(TIRE_SLIP, (byte) 0);
    }

    @Override
    public void shoot(int partUnitIndex, int weaponIndex, List<AimContext> aimContexts, @Nullable LivingEntity operator) {
        if (partUnits.get(partUnitIndex) instanceof WeaponUnit weaponUnit) {
            weaponUnit.shoot(weaponIndex, aimContexts, operator);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            turnAngleO = turnAngle;
            turnAngle = getTurnAngle();
        }
    }

    @Override
    protected void tickPhysics(Vec3 appliedForce) {
        super.tickPhysics(appliedForce);
        int front = 0;
        int rear = 0;
        int frontGrounded = 0;
        int rearGrounded = 0;
        for (var suspension : suspensionUnits) {
            if (suspension.getPivotOffset().z > axleCenter) {
                front++;
                if (suspension.isGrounded()) frontGrounded++;
            } else {
                rear++;
                if (suspension.isGrounded()) rearGrounded++;
            }
        }
        // 有悬挂时，底盘托底不算车轮接地
        double contact = onGround() ? 1 : 0;
        if (hasSuspension()) {
            contact = (double) (frontGrounded + rearGrounded) / suspensionUnits.size();
        }
        wheels.frontContact = front > 0 ? (double) frontGrounded / front : contact;
        wheels.rearContact = rear > 0 ? (double) rearGrounded / rear : contact;
        if (contact == 0 && canWade && isInWater()) {
            wheels.frontContact = wheels.rearContact = 1;
        }
    }

    @Override
    protected Vec3 tickMove() {
        var controlUnit = getDriverControlUnit();
        if (getDriver() == null) {
            controlUnit.reset();
        }

        Vec3 velocity = getDeltaMovement();
        Vec3 heading = VectorUtil.rotToVec(0, getYRot());
        double speed = velocity.horizontalDistance();
        double forward = velocity.dot(heading);
        double lateral = velocity.z * heading.x - velocity.x * heading.z;
        wheels.yaw = getYRot();
        wheels.yawVelocity = -physicsEngine.getYawVelocity();

        int steering = (controlUnit.right ? 1 : 0) - (controlUnit.left ? 1 : 0);
        float step = turnStep;
        if (steering * wheels.yawVelocity * forward < 0 && speed > 0.2 && wheels.rearContact > 0) {
            step *= wheels.counterSteerRate(forward, lateral);
        }
        float turn = maxTurn > 0 ? Mth.approach(getTurnAngle(), steering * maxTurn, step) : 0;
        setTurnAngle(turn);

        double target = controlUnit.holdGear ? manualTargetSpeed(maxSpeedForward, maxSpeedBackward)
                : controlUnit.forward ? maxSpeedForward : controlUnit.backward ? -maxSpeedBackward : 0;
        var physics = physicsEngine.physicsInfo;
        double acceleration = physics.mass > 0 ? PhysicsHelper.accelerationPerTick(1, physics.mass) : 0;
        double drive = 0;
        double brake = 0;
        if (controlUnit.up || forward * target < 0) {
            brake = brakeForce * acceleration;
        } else if (target != 0 && hasPower()) {
            double force = target > 0 ? forwardForce : backwardForce;
            double remaining = Math.abs(target) - (controlUnit.holdGear ? Math.abs(forward) : speed);
            if (controlUnit.holdGear && onGround() && remaining >= 0) {
                remaining += physics.friction * acceleration;
            }
            double available = force * getSuspensionPowerScale() * acceleration;
            drive = Math.copySign(Mth.clamp(remaining, 0, available), target);
        }

        Vec3 movement = wheels.solve(velocity, getSteeringInput(turn), speedRatio(speed),
                drive, brake, controlUnit.up, physicsEngine.getImpactSlip());
        physicsEngine.setWheelYawVelocity((float) -wheels.yawVelocity);
        if (wheels.yaw != getYRot()) {
            setYRot(wheels.yaw);
        }
        entityData.set(FORWARD_SPEED, (float) movement.dot(VectorUtil.rotToVec(0, getYRot())));
        entityData.set(TIRE_SLIP, (byte) Math.round(wheels.skid * 100));
        setDeltaMovement(movement);
        return Vec3.ZERO;
    }

    @Override
    protected void tickEngineSpeed() {
        var controlUnit = getDriverControlUnit();
        super.tickEngineSpeed();
        float engineSpeed = getEngineSpeed();
        boolean forward = controlUnit.holdGear ? getGear() > 0 : controlUnit.forward;
        boolean backward = controlUnit.holdGear ? getGear() < 0 : controlUnit.backward;
        if (forward || backward) {
            if (hasPower()) {
                Vec3 velocity = getDeltaMovement();
                Vec3 vehicleDirection = getLookAngle();
                float angle = (float) Math.toDegrees(VectorUtil.angleBetween(velocity, vehicleDirection));
                if ((angle < 90 && forward) || (angle > 90 && backward)) {
                    setEngineSpeed(Mth.clamp(engineSpeed + 1, 0, driveEngineSpeedLimit()));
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

    @OnlyIn(Dist.CLIENT)
    private void tickTireSqueal() {
        float slip = getTireSlip();
        if (tireSquealSoundInstance == null) {
            tireSlipTicks = slip >= 0.2f ? tireSlipTicks + 1 : 0;
            if (tireSlipTicks >= 5) {
                tireSlipTicks = 0;
                tireSquealSoundInstance = new VehicleSound(AllSounds.TIRE_SQUEAL.get(), slip, 1f, 1f, true, 5, true, true, getId());
                tireSquealSoundInstance.play();
            }
        } else if (slip < 0.08f) {
            tireSquealSoundInstance.stop();
            tireSquealSoundInstance = null;
        } else {
            tireSquealSoundInstance.setVolume(slip);
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void tickSound() {
        super.tickSound();
        tickTireSqueal();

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
            float pitch = (engineSpeed - 60) / 40 * 0.3f + 0.8f;
            if (engineRunSoundInstance == null) {
                SoundEvent engineRunSound = getEngineRunSound();
                if (engineRunSound != null) {
                    engineRunSoundInstance = new VehicleSound(engineRunSound, 1f, viewInfo.soundDistance, 1f, true, 50, true, true, this.getId());
                    engineRunSoundInstance.play();
                }
            } else {
                engineRunSoundInstance.setPitch(pitch);
            }
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void tickParticle() {
        super.tickParticle();
        // 履带印
        trackLength += getDeltaMovement().length();
        if (trackLength >= 0.5) {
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
        if (level().isClientSide() && getDeltaMovement().horizontalDistanceSqr() > 0.01) {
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
            double velocity = Math.abs(entityData.get(FORWARD_SPEED));
            if (engineParticleTick > (maxSpeedForward * 0.5 - velocity) / maxSpeedForward * 10) {
                ParticleUtil.spawnEngineSmoke(this, getLookAngle().normalize().scale(-0.1),
                        (int) Math.ceil(velocity / 16 + 1), 10, 0.2f, 0.3f);
                engineParticleTick = 0;
            } else {
                engineParticleTick += 1;
            }
        }
    }

    public float getForwardSpeed() {
        return this.entityData.get(FORWARD_SPEED);
    }

    private double speedRatio(double speed) {
        return maxSpeedForward > 0 ? Math.min(1, speed / maxSpeedForward) : 0;
    }

    public float getSteeringInput(float turn) {
        return maxTurn > 0 ? turn / maxTurn : 0;
    }

    public float getSteeringAngle(float turn) {
        // 前轮转角随车速变化，方向盘只跟随输入
        double angle = wheels.steeringAngle(getSteeringInput(turn), speedRatio(getDeltaMovement().horizontalDistance()));
        return (float) Math.toDegrees(angle);
    }

    public float getTireSlip() {
        return this.entityData.get(TIRE_SLIP) / 100f;
    }

    public float getTurnAngle() {
        return this.entityData.get(TURN_ANGLE);
    }

    public void setTurnAngle(float value) {
        turnAngle = value;
        this.entityData.set(TURN_ANGLE, value);
    }

    public float getSpeed() {
        return (float) getDeltaMovement().length();
    }

}

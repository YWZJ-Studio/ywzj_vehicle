package org.ywzj.vehicle.entity.vehicle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.all.AllDamageTypes;
import org.ywzj.vehicle.all.AllSounds;
import org.ywzj.vehicle.api.animation.IAnimationEntity;
import org.ywzj.vehicle.api.animation.IAnimationInstance;
import org.ywzj.vehicle.audio.VehicleSound;
import org.ywzj.vehicle.capability.VehicleCapabilityProvider;
import org.ywzj.vehicle.client.render.animation.context.ClientFixedWingVehicleContext;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.FixedWingVehicleDisplay;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.network.message.ClientVehicleAction;
import org.ywzj.vehicle.util.ParticleUtil;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.context.FixedWingVehicleContext;
import org.ywzj.vehicle.vehicle.part.*;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.pojo.AimContext;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.List;
import java.util.Optional;
import java.util.function.DoubleUnaryOperator;

public class FixedWingVehicle extends AbstractVehicle implements IAnimationEntity<FixedWingVehicle, ClientFixedWingVehicleContext> {

    public static final EntityDataAccessor<Float> THROTTLE_LEVEL = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> PITCH_INPUT = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> YAW_INPUT = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> ROLL_INPUT = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> AEROBATIC_SMOKE_ON = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Integer> AEROBATIC_SMOKE_R = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> AEROBATIC_SMOKE_G = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> AEROBATIC_SMOKE_B = SynchedEntityData.defineId(FixedWingVehicle.class, EntityDataSerializers.INT);
    public VehicleCubeOBB aerodynamicCubeOBB;
    public float thrust = 8000f;
    public float thrustK = 1.5f;
    public float ceiling = 512;
    public float xRotInputStep = 0.2f;
    public float yRotInputStep = 0.5f;
    public float zRotInputStep = 0.2f;
    public float airDragKMin = 2f;
    public float airDragKMax = 8f;
    public float liftToDragK = 6;
    public float angleOfAttackMin = -10f;
    public float angleOfAttackMax = 25f;
    public float xRotInputDragK = 1f;
    public float yRotInputDragK = 1f / 4;
    public float zRotInputDragK = 1f / 8;
    public float turnRateBySpeed = 1f / 2.5f;
    public float xTurnRate = 2;
    public float yTurnRate = 3;
    public float zTurnRate = 8;
    public List<Vec3> vortexOffsets;
    public List<Vec3> aerobaticSmokeOffsets;
    public List<AfterburnerUnit> afterburnerUnits;
    public float throttleLevelO;
    public float throttleLevel;
    public float pitchInput;
    public float pitchInputO;
    public float yawInput;
    public float yawInputO;
    public float rollInput;
    public float rollInputO;
    private double yRotDiffO;
    private double stallSpinDirection;
    private boolean angleOfAttackLimiterEnabled = true;
    public LandingGearUnit landingGear;
    public AirbrakeUnit airbrakeUnit;
    public ThrustUnit thrustUnit;
    private VehicleSound engineStartSoundInstance;
    private VehicleSound engineStopSoundInstance;
    private VehicleSound engineRunSoundInstance;
    private VehicleSound engineThrustSoundInstance;
    private VehicleSound landingSoundInstance;
    private VehicleSound aerobaticSmokeSoundInstance;
    private VehicleSound passbySoundInstance;
    private IAnimationInstance<ClientFixedWingVehicleContext> animationInstance;

    public FixedWingVehicle(EntityType<? extends AbstractVehicle> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
        this.driverXYRotControl = true;
        this.renderBeyondRenderDistance = true;
    }

    @Override
    public FixedWingVehicleContext createScriptContext() {
        return new FixedWingVehicleContext(this);
    }

    @Override
    public IAnimationInstance<ClientFixedWingVehicleContext> getAnimationInstance() {
        return animationInstance;
    }

    @Override
    public void initDisplayData(VehicleDisplay<?, ?> display) {
        super.initDisplayData(display);
        if (display instanceof FixedWingVehicleDisplay fixedWingVehicleDisplay) {
            this.animationInstance = fixedWingVehicleDisplay.createAnimationInstance(this);
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(THROTTLE_LEVEL, 0f);
        this.entityData.define(PITCH_INPUT, 0f);
        this.entityData.define(YAW_INPUT, 0f);
        this.entityData.define(ROLL_INPUT, 0f);
        this.entityData.define(AEROBATIC_SMOKE_ON, false);
        this.entityData.define(AEROBATIC_SMOKE_R, 179);
        this.entityData.define(AEROBATIC_SMOKE_G, 179);
        this.entityData.define(AEROBATIC_SMOKE_B, 179);
    }

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putFloat("ThrottleLevel", getThrottleLevel());
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("ThrottleLevel")) {
            setThrottleLevel(Mth.clamp(compound.getFloat("ThrottleLevel"), 0, 100));
        }
        if (landingGear != null) {
            landingGear.setOn(isLandingGearUp());
        }
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        super.writeSpawnData(buffer);
        buffer.writeBoolean(isLandingGearUp());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        super.readSpawnData(buffer);
        if (landingGear != null) {
            landingGear.setOn(isLandingGearUp());
        }
    }

    @Override
    public CompoundTag serializeDistantRenderData() {
        CompoundTag data = super.serializeDistantRenderData();
        data.putFloat("ThrottleLevel", getThrottleLevel());
        data.putFloat("PitchInput", getPitchInput());
        data.putFloat("YawInput", getYawInput());
        data.putFloat("RollInput", getRollInput());
        return data;
    }

    @Override
    public void deserializeDistantRenderData(CompoundTag data) {
        super.deserializeDistantRenderData(data);
        throttleLevelO = throttleLevel = data.getFloat("ThrottleLevel");
        pitchInputO = pitchInput = data.getFloat("PitchInput");
        yawInputO = yawInput = data.getFloat("YawInput");
        rollInputO = rollInput = data.getFloat("RollInput");
    }

    @Override
    public void onClientVehicleAction(ClientVehicleAction message, Player player) {
        if (message.toggleLandingGear) {
            if (landingGear == null) {
                player.displayClientMessage(Component.translatable("tips.no_landing_gear"), true);
            } else if (hasPower()) {
                landingGear.setOn(!isLandingGearUp());
            }
        }
        if (message.toggleAirbrake) {
            if (airbrakeUnit == null) {
                player.displayClientMessage(Component.translatable("tips.no_airbrake"), true);
            } else if (hasPower()) {
                airbrakeUnit.setOn(!airbrakeUnit.isOn());
            }
        }
        if (message.toggleControlAssist && getDriver() == player) {
            angleOfAttackLimiterEnabled = !angleOfAttackLimiterEnabled;
            player.displayClientMessage(Component.translatable(angleOfAttackLimiterEnabled
                    ? "tips.angle_of_attack_limiter_on" : "tips.angle_of_attack_limiter_off"), true);
        }
        if (message.toggleAerobaticSmoke) {
            setAerobaticSmokeOn(!isAerobaticSmokeOn());
            setAerobaticSmokeR(message.aerobaticSmokeR);
            setAerobaticSmokeG(message.aerobaticSmokeG);
            setAerobaticSmokeB(message.aerobaticSmokeB);
            if (isAerobaticSmokeOn()) {
                playVehicleSound(AllSounds.AEROBATICS_SMOKE_START.get(), true);
            }
        }
        super.onClientVehicleAction(message, player);
    }

    @Override
    public void shoot(int partUnitIndex, int weaponIndex, List<AimContext> aimContexts, @Nullable LivingEntity operator) {
        if (partUnits.get(partUnitIndex) instanceof WeaponUnit weaponUnit) {
            weaponUnit.shoot(weaponIndex, aimContexts, operator);
        }
    }

    public SoundEvent getEngineThrustSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("engine_thrust")).orElse(null);
    }

    public SoundEvent getEnginePassbySound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("passby")).orElse(null);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            tickInput();
        } else {
            tickAfterburner();
        }
    }

    @Override
    public void updateOBBs() {
        super.updateOBBs();
        aerodynamicCubeOBB.update(this);
    }

    @Override
    protected void tickEnergy() {
        getCapability(VehicleCapabilityProvider.CAPABILITY).ifPresent(cap -> {
            float fuel = cap.getFuel();
            fuel = org.joml.Math.max(0, fuel - energyInfo.energyConsumptionPerTick * getPower() / 100 * getThrottleLevel() / 100);
            setEnergy(fuel);
        });
    }

    private void tickInput() {
        throttleLevelO = throttleLevel;
        pitchInputO = pitchInput;
        yawInputO = yawInput;
        rollInputO = rollInput;
        if (level().isClientSide()) {
            throttleLevel = getThrottleLevel();
            pitchInput = getPitchInput();
            yawInput = getYawInput();
            rollInput = getRollInput();
        }
    }

    private void tickAfterburner() {
        for (PartUnit<?> partUnit : partUnits) {
            if (partUnit instanceof AfterburnerUnit afterburner) {
                afterburner.setOn(hasPower() && getThrottleLevel() > 100);
            }
        }
    }

    @Override
    protected Vec3 tickMove() {
        var controlUnit = getDriverControlUnit();
        // 三个正交轴
        Vector3f[] axes;
        boolean supported = onGround();
        boolean onGround = hasSuspension() ? supported : level().getBlockState(blockPosition().below()).isSolid();
        if (onGround) {
            axes = getMainCubeOBB().obb().getAxes();
        } else {
            axes = aerodynamicCubeOBB.obb().getAxes();
        }
        Vec3 forwardDirection = new Vec3(axes[2]);
        Vec3 upDirection = new Vec3(axes[1]);
        Vec3 leftDirection = new Vec3(axes[0]);
        // 节流阀
        float throttleLevel;
        if (isDestroyed()) {
            throttleLevel = 0;
        } else {
            throttleLevel = getThrottleLevel();
            if (controlUnit.forward || controlUnit.backward) {
                if (thrustK > 1) {
                    if (controlUnit.forward && throttleLevel + 5 > 100) {
                        throttleLevel = 100 * thrustK;
                    } else if (controlUnit.backward && throttleLevel > 100) {
                        throttleLevel = 100;
                    } else {
                        throttleLevel = Mth.clamp(throttleLevel + (controlUnit.forward ? 5 : -5), 0, 100);
                    }
                } else {
                    throttleLevel = Mth.clamp(throttleLevel + (controlUnit.forward ? 5 : -5), 0, 100);
                }
            }
        }
        setThrottleLevel(Math.max(0f, throttleLevel));
        // 矢量控制
        if (thrustUnit != null) {
            if ((controlUnit.functionalUp || controlUnit.functionalDown)) {
                if (controlUnit.functionalUp) {
                    thrustUnit.setXAimRot(Math.max(thrustUnit.getXAimRot() - 5, thrustUnit.getXRotMin()));
                } else {
                    thrustUnit.setXAimRot(Math.min(thrustUnit.getXAimRot() + 5, thrustUnit.getXRotMax()));
                }
                if (controlUnit.getOperator() instanceof Player player) {
                    player.displayClientMessage(Component.translatable("tips.thrust_vector", thrustUnit.getXAimRot()), true);
                }
            }
        }
        // 三个杆量
        tickInput();
        float xRotInput = pitchInput;
        float yRotInput = yawInput;
        float zRotInput = rollInput;
        // 俯仰偏航滚转输入
        boolean manualPitch = controlUnit.up || controlUnit.down;
        if (manualPitch) {
            xRotInput += (controlUnit.up ? -1 : 1) * xRotInputStep;
            xRotInput = Math.signum(xRotInput) * Math.min(1, Math.abs(xRotInput));
        }
        if (controlUnit.leftYaw || controlUnit.rightYaw) {
            yRotInput += (controlUnit.leftYaw ? 1 : -1) * yRotInputStep;
            yRotInput = Math.signum(yRotInput) * Math.min(1, Math.abs(yRotInput));
        }
        if (controlUnit.left || controlUnit.right) {
            zRotInput += (controlUnit.left ? -1 : 1) * zRotInputStep;
            zRotInput = Math.signum(zRotInput) * Math.min(1, Math.abs(zRotInput));
        }
        // 鼠标瞄准
        if (getDriver() == null) {
            controlUnit.xRot = 0;
            controlUnit.yRot = getYRot();
        }
        Vec3 aimVec = VectorUtil.rotToVec(controlUnit.xRotKeep ? getXRot() : controlUnit.xRot, controlUnit.yRotKeep ? getYRot() : controlUnit.yRot);
        if (!manualPitch) {
            double xDiff = aimVec.dot(upDirection);
            xRotInput = (float) (Math.signum(-xDiff) * Math.min(1, Math.abs(xDiff) * xRotInputStep * 40));
        }
        if (!(controlUnit.leftYaw || controlUnit.rightYaw)) {
            double yDiff = aimVec.dot(leftDirection);
            yRotInput = (float) (Math.signum(yDiff) * Math.min(1, Math.abs(yDiff) * yRotInputStep * 40));
        }
        if (!(controlUnit.left || controlUnit.right)) {
            float yRotDiff = VectorUtil.vecToRot(forwardDirection).y - controlUnit.yRot;
            double yDiff = aimVec.dot(leftDirection);
            float zRot = getZRot();
            if (Math.abs(yRotDiff) > 5) {
                if (Math.abs(yDiff) <= 0.05) {
                    // 滚转保持
                    zRotInput = zRotInput / 4;
                } else {
                    // 滚转倾向目标位置
                    zRotInput = (float) (Math.signum(-yDiff) * Math.min(1, Math.abs(yDiff) * zRotInputStep * 4));
                }
            } else {
                // 滚转自动回正
                float toZRotInput = -Math.signum(zRot) * Math.min(1, Math.abs(zRot) / 128);
                float zRotInputDiff = toZRotInput - zRotInput;
                if (Math.abs(zRotInputDiff) < zRotInputStep) {
                    zRotInput = toZRotInput;
                } else {
                    zRotInput += Math.signum(zRotInputDiff) * zRotInputStep;
                }
            }
        }
        double mass = physicsEngine.physicsInfo.mass;
        // 空速
        Vec3 airSpeed = getDeltaMovement();
        // 地面航行
        if (onGround) {
            double al = airSpeed.length();
            if (controlUnit.leftYaw || controlUnit.rightYaw) {
                float k = (float) (al / 1.4);
                setYRot(getYRot() + (controlUnit.leftYaw ? -k : k));
                forwardDirection = getLookAngle();
                airSpeed = forwardDirection.scale(Math.max(0, al - 0.0001));
            }
            if (isLandingGearUp() && airSpeed.length() > 0.1) {
                airSpeed = airSpeed.normalize().scale(Math.max(0, al - 0.001));
                hurt(AllDamageTypes.Sources.vehicleCollision(level().registryAccess(), this, this.getDriver(), null), 1);
            } else if (controlUnit.backward) {
                airSpeed = airSpeed.normalize().scale(Math.max(0, al - 0.0001));
            }
        }
        float airDensity = airDensityAt(getY());
        // 推力衰减
        float thrustScale = Mth.lerp(airDensity, 0.2f, 1f);
        float power = throttleLevel / 100 * getPower() / 100 * thrustScale;
        float thrust = this.thrust * power;
        // 推力加速度
        double a = PhysicsHelper.accelerationPerTick(thrust, mass);
        Vec3 thrustDirection = onGround ? new Vec3(forwardDirection.x, 0, forwardDirection.z).normalize() : forwardDirection;
        if (thrustUnit != null) {
            thrustDirection = thrustUnit.worldVec();
        }
        airSpeed = airSpeed.add(thrustDirection.scale(a));
        // 迎角
        double degreeX = angleOfAttack(airSpeed, upDirection, forwardDirection);
        Vec3 liftAxis = airSpeed.cross(leftDirection);
        // 空气阻力
        float scaleAir = Math.max(0.001f, airDensity);
        Vec3 airDirection = airSpeed.normalize();
        double k = Mth.lerp(Math.abs(airDirection.dot(upDirection)), airDragKMin, airDragKMax);
        double al = airSpeed.length();
        double speedSquared = al * al * PhysicsHelper.TICKS_PER_SECOND_SQUARED;
        double f = speedSquared * k;
        airSpeed = airDirection.scale(al - PhysicsHelper.accelerationPerTick(f, mass));
        // 升力
        double aRaw = airSpeed.length();
        double wingSpeedSquared = liftAxis.lengthSqr() * PhysicsHelper.TICKS_PER_SECOND_SQUARED;
        double fl = wingSpeedSquared * scaleAir * liftFactor(degreeX);
        if (isDestroyed()) {
            fl *= 0.2;
        }
        Vec3 liftDirection = liftAxis.normalize();
        Vec3 force = liftDirection.scale(fl);
        if (fl != 0) {
            airSpeed = airSpeed.add(liftDirection.scale(PhysicsHelper.accelerationPerTick(fl, mass)));
        }
        // 尾舵力
        double angelY = VectorUtil.angleBetween(airSpeed, leftDirection) - Math.PI / 2;
        double at = airSpeed.dot(forwardDirection);
        double ft = at * at * PhysicsHelper.TICKS_PER_SECOND_SQUARED * 8 * k * Math.sin(angelY);
        airSpeed = airSpeed.add(leftDirection.scale(PhysicsHelper.accelerationPerTick(ft, mass)));
        // 操控面与部件阻力
        double controlDrag = Math.abs(yRotInput) * yRotInputDragK
                + Math.abs(zRotInput) * zRotInputDragK
                + (landingGear != null ? landingGear.level() * landingGear.getDragK() : 0)
                + (airbrakeUnit != null ? airbrakeUnit.level() * airbrakeUnit.getDragK() : 0);
        double drag = PhysicsHelper.accelerationPerTick(speedSquared * airDragKMin, mass);
        aRaw -= drag * controlDrag;
        double pitchDrag = drag * xRotInputDragK;
        airDirection = airSpeed.normalize();
        Quaternionf q = rotYXZ();
        boolean airborne = !onGround && !supported && !isInWater();
        if (airborne && angleOfAttackLimiterEnabled && !manualPitch && !controlUnit.xRotKeep
                && getDriver() instanceof Player && xRotInput != 0 && aRaw > 0) {
            boolean dive = xRotInput > 0 && upDirection.y > 0 && aimVec.y < 0 && aimVec.y < forwardDirection.y;
            xRotInput = limitPitchInput(xRotInput, zRotInput, degreeX, q, axes, airDirection,
                    aRaw, pitchDrag, scaleAir, thrustDirection.scale(a), dive);
        }
        airSpeed = airDirection.scale(aRaw - Math.abs(xRotInput) * pitchDrag);
        double ke = scaleAir * airSpeed.length() * turnRateBySpeed;
        applyRollAndPitch(q, zRotInput, xRotInput, ke);
        // 偏航
        double yRotDiff;
        if (yRotInput != 0) {
            double d0 = Math.min(yTurnRate, ke * yTurnRate);
            double d1 = yRotInput * d0;
            double d2 = Math.toDegrees(VectorUtil.angleBetween(airSpeed, leftDirection) - Math.PI / 2);
            double d3 = Math.min(1, 2 / Math.abs(d2));
            double r1 = d1 * d3;
            if (thrustUnit != null) {
                r1 += yRotInput * yTurnRate / 2f * power * Math.abs(thrustUnit.worldRot().x - getXRot()) / 90;
            }
            yRotDiff = Math.toRadians(r1);
        } else {
            // 无输入时尾舵使得自动回正
            double d = VectorUtil.angleBetween(airSpeed, leftDirection) - Math.PI / 2;
            yRotDiff = ke * -d / 5;
        }
        // 失速尾旋
        Vec3 downDirection = upDirection.scale(-1);
        double stallAngle = VectorUtil.angleBetween(airSpeed, downDirection);
        if (onGround || airSpeed.lengthSqr() < 1.0E-6 || stallAngle >= Math.toRadians(50)) {
            stallSpinDirection = 0;
        } else if (stallAngle < Math.PI / 4) {
            double vd = airSpeed.dot(downDirection);
            yRotDiff += stallSpinRotation(yRotDiff, -leftDirection.y, vd);
        }
        q.rotateY((float) yRotDiff);
        yRotDiffO = onGround ? 0 : yRotDiff;
        Vector3f rot = new Vector3f();
        q.getEulerAnglesYXZ(rot);
        setXRot((float) Math.toDegrees(rot.x));
        setYRot((float) Math.toDegrees(-rot.y));
        setZRot((float) Math.toDegrees(rot.z));
        setDeltaMovement(airSpeed);
        setPitchInput(xRotInput);
        setYawInput(yRotInput);
        setRollInput(zRotInput);
        return force;
    }

    private float airDensityAt(double altitude) {
        if (altitude >= ceiling) {
            return 0f;
        }
        if (altitude <= 64) {
            return 1f;
        }
        return (float) Math.sqrt((ceiling - altitude) / (ceiling - 64));
    }

    private double angleOfAttack(Vec3 airSpeed, Vec3 upDirection, Vec3 forwardDirection) {
        return Math.toDegrees(Math.atan2(-airSpeed.dot(upDirection), airSpeed.dot(forwardDirection)));
    }

    private double liftFactor(double degreeX) {
        double angle = Mth.clamp(degreeX, angleOfAttackMin, angleOfAttackMax);
        double k = airDragKMin * liftToDragK;
        if (angle < 0) {
            k *= 1 - 2 * angle / angleOfAttackMin;
        } else if (angle > 0) {
            double dragK = Mth.lerp(Math.sin(Math.toRadians(angle)), airDragKMin, airDragKMax);
            k = dragK * (liftToDragK + 2 * angle / angleOfAttackMax);
        }
        if (degreeX != angle) {
            double exceed = (degreeX - angle) / 5;
            k *= Math.exp(-exceed * exceed);
        }
        return k;
    }

    private void applyRollAndPitch(Quaternionf q, float zRotInput, float xRotInput, double ke) {
        if (zRotInput != 0) {
            double d = Math.min(zTurnRate, ke * zTurnRate);
            q.rotateZ((float) Math.toRadians(zRotInput * d));
        }
        if (xRotInput != 0) {
            double d = Math.min(xTurnRate, ke * xTurnRate);
            q.rotateX((float) Math.toRadians(xRotInput * d));
        }
    }

    private float limitPitchInput(float xRotInput, float zRotInput, double degreeX, Quaternionf q, Vector3f[] axes,
                                  Vec3 airDirection, double speed, double pitchDrag, float scaleAir, Vec3 thrust, boolean dive) {
        Vec3 localUp = new Vec3(q.transformInverse(axes[1], new Vector3f()));
        Vec3 localForward = new Vec3(q.transformInverse(axes[2], new Vector3f()));
        Vector3f localThrust = q.transformInverse(thrust.toVector3f());
        // 按下一刻的空速和机翼朝向预测攻角
        DoubleUnaryOperator predictAngle = input -> {
            Vec3 velocity = airDirection.scale(speed - Math.abs(input) * pitchDrag);
            Quaternionf rotation = new Quaternionf(q);
            applyRollAndPitch(rotation, zRotInput, (float) input, scaleAir * velocity.length() * turnRateBySpeed);
            Vector3f nextSpeed = rotation.transformInverse(velocity.add(0, -PhysicsEngine.G, 0).toVector3f()).add(localThrust);
            return angleOfAttack(new Vec3(nextSpeed), localUp, localForward);
        };
        double angle = predictAngle.applyAsDouble(xRotInput);
        if (angle <= angleOfAttackMax && (dive || angle >= angleOfAttackMin)) {
            return xRotInput;
        }
        // 已失速时允许改出，不主动反向打杆
        boolean high = angle > angleOfAttackMax;
        double neutral = predictAngle.applyAsDouble(0);
        if (high ? angle < degreeX || angle <= neutral : angle > degreeX || angle >= neutral) {
            return xRotInput;
        }
        if (high ? neutral >= angleOfAttackMax : neutral <= angleOfAttackMin) {
            return 0;
        }
        // 二分求不越界的最大杆量
        float safe = 0;
        float unsafe = xRotInput;
        for (int i = 0; i < 10; i++) {
            float input = (safe + unsafe) / 2;
            double predicted = predictAngle.applyAsDouble(input);
            if (high ? predicted > angleOfAttackMax : predicted < angleOfAttackMin) {
                unsafe = input;
            } else {
                safe = input;
            }
        }
        return safe;
    }

    private double stallSpinRotation(double yRotDiff, double bank, double downwardSpeed) {
        // 一次连续失速只选择一次方向
        if (stallSpinDirection == 0) {
            if (Math.abs(yRotDiffO) > Math.toRadians(0.05)) {
                stallSpinDirection = Math.signum(yRotDiffO);
            } else if (Math.abs(bank) > 0.01) {
                stallSpinDirection = Math.signum(bank);
            } else {
                stallSpinDirection = Math.signum(yRotDiff);
            }
        }
        return Math.PI / 72 * Math.min(1.5, downwardSpeed) * stallSpinDirection;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void tickSound() {
        super.tickSound();
        boolean onGround = hasSuspension() ? suspensionUnits.stream().anyMatch(SuspensionUnit::isGrounded)
                : level().getBlockState(blockPosition().below()).isSolid();
        double speed = getDeltaMovement().length();
        if (onGround) {
            if (speed > 0.05) {
                if (landingSoundInstance == null) {
                    landingSoundInstance = new VehicleSound(AllSounds.LANDING.get(), 1f, viewInfo.soundDistance, 1f, true, 50, false, true, this.getId());
                    landingSoundInstance.play();
                }
            } else if (landingSoundInstance != null) {
                landingSoundInstance.stop();
                landingSoundInstance = null;
            }
        } else if (landingSoundInstance != null) {
            landingSoundInstance.stop();
            landingSoundInstance = null;
        }
        float engineSpeed = getPower();
        if (engineSpeed == 0) {
            if (engineRunSoundInstance != null) {
                engineRunSoundInstance.stop();
                engineRunSoundInstance = null;
            }
            if (engineStartSoundInstance != null) {
                engineStartSoundInstance.stop();
                engineStartSoundInstance = null;
            }
            if (engineThrustSoundInstance != null) {
                engineThrustSoundInstance.stop();
                engineThrustSoundInstance = null;
            }
            return;
        }
        if (engineSpeed < 50 && engineRunSoundInstance != null && engineStopSoundInstance == null) {
            SoundEvent engineStopSound = getEngineStopSound();
            if (engineStopSound != null) {
                engineStopSoundInstance = new VehicleSound(engineStopSound, 1f, viewInfo.soundDistance, 1f, false, 50, true, true, this.getId());
                engineStopSoundInstance.play();
            }
            if (engineStartSoundInstance != null) {
                engineStartSoundInstance.setVolume(engineSpeed / 100);
            }
        }
        if (engineSpeed > 0) {
            if (engineSpeed > 50 && engineStopSoundInstance != null) {
                engineStopSoundInstance = null;
            }
            if (engineSpeed < 20 && engineStartSoundInstance == null) {
                SoundEvent engineStartSound = getEngineStartSound();
                if (engineStartSound != null) {
                    engineStartSoundInstance = new VehicleSound(engineStartSound, 1f, viewInfo.soundDistance, 1f, false, 0, false, false, this.getId());
                    engineStartSoundInstance.play();
                }
            }
            if (engineSpeed > 50 && engineRunSoundInstance == null) {
                SoundEvent engineRunSound = getEngineRunSound();
                if (engineRunSound != null) {
                    engineRunSoundInstance = new VehicleSound(engineRunSound, 1f, viewInfo.soundDistance, 0.8f, true, 50, true, true, this.getId());
                    engineRunSoundInstance.play();
                }
            }
            if (engineRunSoundInstance != null) {
                engineRunSoundInstance.setPitch(Math.max(0.8f, 0.8f + 0.2f * engineSpeed / 100));
            }
            if (getThrottleLevel() > 100 && engineThrustSoundInstance == null) {
                SoundEvent engineThrustSound = getEngineThrustSound();
                if (engineThrustSound != null) {
                    engineThrustSoundInstance = new VehicleSound(engineThrustSound, 1f, viewInfo.soundDistance, 1f, true, 50, true, true, this.getId());
                    engineThrustSoundInstance.play();
                }
            } else if (getThrottleLevel() <= 100 && engineThrustSoundInstance != null) {
                engineThrustSoundInstance.stop();
                engineThrustSoundInstance = null;
            }
        }
        if (speed > 1 && !onGround) {
            Player player = LocalVehiclePlayer.instance.getPlayer();
            if (player.getVehicle() != this) {
                if (passbySoundInstance == null && player.distanceTo(this) < 32) {
                    SoundEvent passbySound = getEnginePassbySound();
                    if (passbySound != null) {
                        passbySoundInstance = new VehicleSound(passbySound, 1f, viewInfo.soundDistance, 1f, false, 0, false, false, this.getId());
                        passbySoundInstance.play();
                    }
                } else if (passbySoundInstance != null && player.distanceTo(this) > 64) {
                    passbySoundInstance = null;
                }
            }
        }
        if (isAerobaticSmokeOn() && aerobaticSmokeSoundInstance == null) {
            aerobaticSmokeSoundInstance = new VehicleSound(AllSounds.AEROBATICS_SMOKE_LOOP.get(), 1f, viewInfo.soundDistance, 1f, true, 50, false, true, this.getId());
            aerobaticSmokeSoundInstance.play();
        } else if (!isAerobaticSmokeOn() && aerobaticSmokeSoundInstance != null) {
            aerobaticSmokeSoundInstance.stop();
            aerobaticSmokeSoundInstance = null;
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void tickParticle() {
        super.tickParticle();
        Vec3 airSpeed = getDeltaMovement();
        if (airSpeed.length() > 1) {
            Vector3f[] axes = aerodynamicCubeOBB.obb().getAxes();
            double degreesX = angleOfAttack(airSpeed, new Vec3(axes[1]), new Vec3(axes[2]));
            if (degreesX < angleOfAttackMin * 3f || degreesX > angleOfAttackMax * 0.9f) {
                ParticleUtil.spawnWingVortices(this, vortexOffsets);
            }
        }
        // 引擎烟
        if (hasPower()) {
            float engineSpeed = getPower();
            float throttlelevel = getThrottleLevel();
            if ((engineSpeed > 0 && engineParticleTick > Mth.clamp(10 - throttlelevel / 10, 3, 10))) {
                ParticleUtil.spawnEngineSmoke(this, getLookAngle().normalize().scale(-0.3),
                        1, 20, 0.3f, 0.4f);
                engineParticleTick = 0;
            } else {
                engineParticleTick += 1;
            }
        }
        // 特技拉烟
        if (level().isClientSide() && isAerobaticSmokeOn() && aerobaticSmokeOffsets != null) {
            ParticleUtil.spawnAerobaticSmoke(level(), random, aerobaticSmokeOffsets,
                    position(), new Vec3(xo, yo, zo), getDeltaMovement(),
                    pos -> relativeRotPos(pos, false),
                    getAerobaticSmokeR() / 255f,
                    getAerobaticSmokeG() / 255f,
                    getAerobaticSmokeB() / 255f);
        }
    }

    public float getThrottleLevel() {
        return this.entityData.get(THROTTLE_LEVEL);
    }

    public void setThrottleLevel(float value) {
        throttleLevel = value;
        this.entityData.set(THROTTLE_LEVEL, value);
    }

    public float getPitchInput() {
        return this.entityData.get(PITCH_INPUT);
    }

    public void setPitchInput(float value) {
        pitchInput = value;
        this.entityData.set(PITCH_INPUT, value);
    }

    public float getYawInput() {
        return this.entityData.get(YAW_INPUT);
    }

    public void setYawInput(float value) {
        yawInput = value;
        this.entityData.set(YAW_INPUT, value);
    }

    public float getRollInput() {
        return this.entityData.get(ROLL_INPUT);
    }

    public void setRollInput(float value) {
        rollInput = value;
        this.entityData.set(ROLL_INPUT, value);
    }

    public boolean isLandingGearUp() {
        return landingGear != null && landingGear.isOn();
    }

    public boolean isAirbrakeOn() {
        return airbrakeUnit != null && airbrakeUnit.isOn();
    }

    public boolean isAerobaticSmokeOn() {
        return this.entityData.get(AEROBATIC_SMOKE_ON);
    }

    public void setAerobaticSmokeOn(boolean value) {
        this.entityData.set(AEROBATIC_SMOKE_ON, value);
    }

    public int getAerobaticSmokeR() {
        return this.entityData.get(AEROBATIC_SMOKE_R);
    }

    public void setAerobaticSmokeR(int value) {
        this.entityData.set(AEROBATIC_SMOKE_R, value);
    }

    public int getAerobaticSmokeG() {
        return this.entityData.get(AEROBATIC_SMOKE_G);
    }

    public void setAerobaticSmokeG(int value) {
        this.entityData.set(AEROBATIC_SMOKE_G, value);
    }

    public int getAerobaticSmokeB() {
        return this.entityData.get(AEROBATIC_SMOKE_B);
    }

    public void setAerobaticSmokeB(int value) {
        this.entityData.set(AEROBATIC_SMOKE_B, value);
    }

}

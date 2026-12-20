package org.ywzj.vehicle.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import org.joml.Math;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.api.event.VehicleCollectCollisionEvent;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.part.SuspensionUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.PhysicsInfo;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.*;
import java.util.function.Function;

public class PhysicsEngine {

    public static final double MAGIC_NUMBER = .943;
    public static float G = PhysicsHelper.GRAVITY / PhysicsHelper.TICKS_PER_SECOND_SQUARED;
    private static final double BODY_CONTACT_SKIN = 0.02;
    private static final double BODY_CONTACT_RECOVERY = 0.25;
    private static final double BODY_CONTACT_SLOP = 0.002;
    private static final int SUSPENSION_SUBSTEPS = 8;
    private static final double SPEED_EPSILON = 1.0E-6;
    private static final double IMPACT_FRICTION = 0.25;
    private static final double HARD_IMPACT_SPEED = 0.5;
    public final AbstractVehicle vehicle;
    public PhysicsInfo physicsInfo;
    public float bounce = 0.05f;
    public float angularDampingGround = 0.88f;
    public float angularDampingAir = 0.96f;
    public float torqueScale = 4.0f;
    public float maxRotV = 0.3f;
    public float rotV = 0;
    public int rotTick;
    public Quaternionf stepRot;
    public Vector3f localRotAxisStart;
    public Vector3f localRotAxisStartO;
    public Vector3f localRotAxisEnd;
    public Vector3f localRotAxisEndO;
    public Vector3f localRotAxisVec;
    public Vector3f planeSupport;
    public Vector3f planeU;
    public Vector3f planeV;
    public Vector3f velocity = new Vector3f(0, 0, 0);
    public Vector3f velocityO = new Vector3f(0, 0, 0);
    public boolean lockZRot;
    public boolean lockCenterRot;
    private final Set<VehicleCubeOBB.CubePoint> vehicleContactPoints = new HashSet<>();
    private boolean suspensionGrounded;
    private float suspensionPitchVelocity;
    private float suspensionRollVelocity;
    private float impactYawVelocity;
    private float impactSlip;
    private float submergedRatio;
    private double climbStartHeight = Double.NaN;
    private boolean climbBlocked;
    public int stuckTick;

    private record BodyContacts(List<VehicleCubeOBB.CubePoint> touchPoints, Map<VehicleCubeOBB.CubePoint, Double> supports) {}
    private record BodySupportContact(double pitchArm, double rollArm, double gap) {}
    private record SuspensionImpactContact(double pitchArm, double rollArm, double inverseEffectiveMass) {}
    private record ImpactAxis(Vec3 angularResponse, double inverseEffectiveMass, double speed) {}
    private record WallContact(Vec3 point, VehicleCubeOBB.CubeFace face, double depth) {}
    private record TowContact(double pitchArm, double rollArm, double inversePitchInertia, double inverseRollInertia) {}
    private record SuspensionContact(SuspensionUnit<?> unit, double compression, double minCompression, double maxCompression, double weight, double verticalArm, double pitchArm, double rollArm) {}
    private record SupportCorrection(double verticalArm, double pitchArm, double rollArm, double gap, double maxSpeed) {}

    public PhysicsEngine(AbstractVehicle vehicle) {
        this.vehicle = vehicle;
        this.physicsInfo = new PhysicsInfo();
    }

    public void tick(Vec3 force) {
        force = force.scale(1.0 / PhysicsHelper.TICKS_PER_SECOND_SQUARED);
        VehicleCubeOBB cube = physicsCube();
        List<SuspensionUnit<?>> suspensions = vehicle.getSuspensionUnits();
        boolean hasSuspension = vehicle.hasSuspension();
        if (hasSuspension) {
            // 实体移动时已经走过一次竖直位移，先撤回这部分，交给悬挂分步计算
            double movedY = Math.abs(vehicle.deltaMovementO.y) < 0.001 ? 0 : vehicle.deltaMovementO.y;
            vehicle.setPos(vehicle.getX(), vehicle.getY() - movedY, vehicle.getZ());
        }
        cube.update(vehicle);
        Vector3f[] axes = cube.obb().getAxes();
        climbBlocked = false;
        BodyContacts contacts = collectContacts(axes, hasSuspension && vehicle.collision);
        Map<Vec3, List<WallContact>> walls = Map.of();
        if (vehicle.collision) {
            // 先尝试爬坡，抬升后重新采样，避免把能越过的台阶当成墙
            if (hasSuspension && climb(contacts.touchPoints)) {
                cube.update(vehicle);
                contacts = collectContacts(axes, true);
            }
            walls = collectWallContacts(contacts.touchPoints, axes);
            // 高速撞击时按最深的接触点沿法线退回
            Vec3 correction = Vec3.ZERO;
            for (var entry : walls.entrySet()) {
                if (vehicle.deltaMovementO.dot(entry.getKey()) < -HARD_IMPACT_SPEED) {
                    double depth = entry.getValue().stream().mapToDouble(WallContact::depth).max().orElse(0);
                    if (depth > 0) {
                        correction = correction.add(entry.getKey().scale(depth + BODY_CONTACT_SKIN));
                    }
                }
            }
            if (correction.lengthSqr() > 0) {
                vehicle.setPos(vehicle.position().add(correction));
                cube.update(vehicle);
                contacts = collectContacts(axes, hasSuspension);
            }
        }
        suspensionGrounded = false;
        velocityO.set(this.velocity);
        Vec3 velocity = vehicle.getDeltaMovement();
        this.velocity.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
        for (SuspensionUnit<?> suspension : suspensions) {
            suspension.simulate();
            suspensionGrounded |= suspension.isGrounded();
        }
        if (vehicle.collision) {
            motionByImpact(contacts.touchPoints, axes, walls);
        }
        decelerationByFriction(contacts.touchPoints);
        force = force.add(motionByBuoyancy());
        try {
            if (hasSuspension) {
                motionBySuspension(suspensions, contacts.supports);
            } else {
                rotAndFallByGravity(contacts.touchPoints, axes, force.toVector3f());
            }
        } finally {
            rightInLiquid();
        }
        rotateByImpact(hasSuspension);
        vehicle.setDeltaMovement(new Vec3(this.velocity));
    }

    /**
     * 根据车头、车尾和底盘碰到的地形尝试抬升车身，抬升后需要重新采样
     */
    public boolean climb(List<VehicleCubeOBB.CubePoint> touchPoints) {
        touchPoints = touchPoints.stream().filter(point -> !vehicleContactPoints.contains(point)).toList();
        VehicleCubeOBB physicsCube = physicsCube();
        Vec3 bottomPosition = vehicle.relativeRotPos(physicsCube.offset()
                .add(new Vec3(0, physicsCube.bottomPoint.obbLocalPos().y + 0.01f, 0))
                .add(vehicle.position()), true);
        boolean hasSuspension = vehicle.hasSuspension();
        if (hasSuspension && !canSuspensionClimb(touchPoints, bottomPosition.y)) {
            return false;
        }
        List<VehicleCubeOBB.CubePoint> climbPoints = touchPoints.stream().filter(p ->
                        p.cubeFace() == VehicleCubeOBB.CubeFace.FRONT
                                || p.cubeFace() == VehicleCubeOBB.CubeFace.BOTTOM
                                || p.cubeFace() == VehicleCubeOBB.CubeFace.BACK)
                .toList();
        if (climbPoints.isEmpty()) {
            return false;
        }
        if (vehicle.getXRot() < -15) {
            return false;
        }
        // 接触点的高度差达到两个采样间距时不爬坡，车身倾斜时还要排除只有一排点接触的情况
        DoubleSummaryStatistics stats = climbPoints.stream()
                .mapToDouble(p -> p.obbLocalPos().y)
                .summaryStatistics();
        double yRange = stats.getMax() - stats.getMin();
        double liftLimit = physicsCube.spaceY * 2;
        boolean level = Math.abs(vehicle.getXRot()) < 0.1 && Math.abs(vehicle.getZRot()) < 0.1;
        if (yRange >= liftLimit - BODY_CONTACT_SLOP || (!level && yRange < physicsCube.spaceY - BODY_CONTACT_SLOP)) {
            return false;
        }
        double liftHeight;
        if (hasSuspension) {
            liftHeight = contactSurfaceHeight(climbPoints.stream().max(Comparator.comparingDouble(p -> p.cubePointContext.blockPos().y)).orElseThrow());
        } else {
            DoubleSummaryStatistics surfaces = climbPoints.stream().mapToDouble(PhysicsEngine::contactSurfaceHeight).summaryStatistics();
            if (!level && surfaces.getMax() - surfaces.getMin() <= BODY_CONTACT_SLOP) {
                return false;
            }
            liftHeight = surfaces.getMax();
        }
        // 单次抬升不超过实体的最大跨步高度，避免一步跳到障碍顶部
        double toLift = Mth.clamp(liftHeight - bottomPosition.y, 0, vehicle.maxUpStep());
        if (toLift <= 0) {
            return false;
        }
        vehicle.setPos(vehicle.position().x, vehicle.position().y + toLift, vehicle.position().z);
        return true;
    }

    private void motionByImpact(List<VehicleCubeOBB.CubePoint> touchPoints, Vector3f[] axes,
                                Map<Vec3, List<WallContact>> walls) {
        VehicleCubeOBB physicsCube = vehicle.getMainCubeOBB();
        boolean hasSuspension = vehicle.hasSuspension();
        WallContact stuckContact = null;
        Vec3 stuckNormal = Vec3.ZERO;
        double velocityO = this.velocity.length();
        // 把法线相同的采样点合并，在平均位置施加一次冲量，避免重复计算同一次撞击
        for (var entry : walls.entrySet()) {
            // 撞地只修正穿透和下落速度，不参与撞墙冲量和破墙判定
            if (entry.getKey().y > 0) {
                continue;
            }
            List<WallContact> contacts = entry.getValue();
            Vec3 point = contacts.stream().map(WallContact::point).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / contacts.size());
            if (physicsInfo.mass > 0 && resolveImpact(point, entry.getKey(), null)) {
                stuckContact = contacts.get(0);
                stuckNormal = entry.getKey();
            }
        }
        Vec3 velocity = new Vec3(this.velocity);
        List<VehicleCubeOBB.CubePoint> bottomContacts = new ArrayList<>();
        for (VehicleCubeOBB.CubePoint touchPoint : touchPoints) {
            VehicleCubeOBB.CubeFace face = touchPoint.cubeFace();
            if (face == VehicleCubeOBB.CubeFace.TOP || face == VehicleCubeOBB.CubeFace.BOTTOM) {
                if (velocity.y > -0.1 && touchPoint.obbLocalPos().y < -physicsCube.obb().extents().y - 0.01) {
                    continue;
                }
                // 有悬挂时把底盘接触点放在一起求解，让单侧触地也能带动车身倾斜
                if (hasSuspension && face == VehicleCubeOBB.CubeFace.BOTTOM) {
                    bottomContacts.add(touchPoint);
                    continue;
                }
                Vec3 axesY = new Vec3(axes[1]).normalize();
                double d = velocity.dot(axesY);
                if (touchPoint.cubeFace() == VehicleCubeOBB.CubeFace.TOP) {
                    if (d > 0) {
                        velocity = VectorUtil.projectToPlane(velocity, axes, 0, 2);
                    } else {
                        velocity = velocity.subtract(axesY.scale(d)).add(axesY.scale(-bounce));
                    }
                } else {
                    if (d < 0) {
                        velocity = VectorUtil.projectToPlane(velocity, axes, 0, 2);
                    }
                    if (!hasSuspension && velocity.dot(axesY) < 0.1f) {
                        float offsetY = (float) (physicsCube().offset().y - physicsCube.height / 2);
                        Vec3 testPos = new Vec3(touchPoint.cachedWorldPos().add(0, 0.1f + offsetY, 0));
                        BlockPos testBlockPos = BlockPos.containing(testPos);
                        BlockState blockState = vehicle.level().getBlockState(testBlockPos);
                        if (blockState.isSolid()) {
                            if (!isHalfBlock(touchPoint.cubePointContext.blockState()) || testPos.y < testBlockPos.getY() + 0.55) {
                                double tilt = Math.acos(Mth.clamp(axesY.y, -1, 1));
                                double peakTilt = Math.toRadians(15);
                                double zeroTilt = Math.toRadians(30);
                                double tiltRatio = tilt <= peakTilt
                                        ? tilt / peakTilt
                                        : Math.max(0, (zeroTilt - tilt) / (zeroTilt - peakTilt));
                                double supportVelocity = Mth.lerp(tiltRatio, 0, 0.01);
                                velocity = velocity.add(axesY.scale(supportVelocity));
                            }
                        }
                    }
                }
            }
        }
        velocity = motionBySuspensionImpact(velocity, bottomContacts, axes);
        // 高速撞击或无法越障时，去掉朝向接触面的速度，保留切向分量
        for (Vec3 normal : walls.keySet()) {
            double outwardSpeed = velocity.dot(normal);
            if (outwardSpeed < 0 && (climbBlocked || vehicle.deltaMovementO.dot(normal) < -HARD_IMPACT_SPEED)) {
                velocity = velocity.subtract(normal.scale(outwardSpeed));
            }
        }
        Vec3 testPos = new Vec3(physicsCube.obb().center());
        BlockPos testBlockPos = BlockPos.containing(testPos);
        BlockState blockState = vehicle.level().getBlockState(testBlockPos);
        if (!hasSuspension && blockState.isSolid()
                && blockState.getCollisionShape(vehicle.level(), testBlockPos).toAabbs().stream().anyMatch(box -> box.move(testBlockPos).contains(testPos))) {
            velocity = velocity.add(0, 0.1, 0);
        }
        if (stuckContact == null) {
            stuckTick = Math.max(stuckTick - 1, 0);
        } else {
            if (++stuckTick == 10) {
                if (physicsInfo.canDestroyBlock && AllConfigs.common.canDestroyBlock.get()) {
                    destroyWall(stuckContact.face, stuckNormal);
                }
                stuckTick -= 2;
            }
            // 碰撞造成的姿态变化已经算过，调整上帧速度的参考值，避免悬挂再把撞墙当成刹车
            this.velocityO.add(velocity.subtract(vehicle.getDeltaMovement()).toVector3f());
        }
        this.velocity.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
        double velocityDiff = velocityO - velocity.length();
        if (velocityDiff > 0.5) {
            DamageSystem.impactHurt(velocityDiff, vehicle);
        }
    }

    /**
     * 处理载具之间的水平碰撞，载具上下叠放时的支撑另行计算
     */
    public void push(PhysicsEngine other) {
        if (!vehicle.collision || !other.vehicle.collision || vehicle.noPhysics || other.vehicle.noPhysics
                || vehicle.isPassengerOfSameVehicle(other.vehicle)) {
            return;
        }
        physicsCube().update(vehicle);
        other.physicsCube().update(other.vehicle);
        if (!OBB.isColliding(physicsCube().obb(), other.physicsCube().obb())) {
            return;
        }
        vehicle.impact(other.vehicle);
        // 两车都可能收到碰撞回调，只由实体 ID 较小的一方给双方施加冲量
        if (vehicle.getId() > other.vehicle.getId() || !other.vehicle.isPushable()) {
            return;
        }
        Optional<OBB.HorizontalContact> contact = physicsCube().obb().horizontalContact(other.physicsCube().obb());
        if (contact.isEmpty() || physicsInfo.mass <= 0 || other.physicsInfo.mass <= 0) {
            return;
        }
        OBB.HorizontalContact hit = contact.get();
        velocity.set(vehicle.getDeltaMovement().toVector3f());
        other.velocity.set(other.vehicle.getDeltaMovement().toVector3f());
        if (resolveImpact(hit.point(), hit.normal().scale(-1), other)) {
            setVelocity(new Vec3(velocity));
            other.setVelocity(new Vec3(other.velocity));
        }
        // 把重叠的车体分开，较轻的车移动更多，这一步不改变车速
        double correction = Math.min(0.1, (hit.depth() - BODY_CONTACT_SLOP) * 0.25);
        if (correction > 0) {
            double ratio = physicsInfo.mass / (physicsInfo.mass + other.physicsInfo.mass);
            applyPositionCorrection(hit.normal().scale(-correction * (1 - ratio)));
            other.applyPositionCorrection(hit.normal().scale(correction * ratio));
        }
    }

    private void rotateByImpact(boolean hasSuspension) {
        impactSlip = Math.max(0, impactSlip - 0.06f);
        if (lockCenterRot) {
            impactYawVelocity = 0;
            return;
        }
        // 有悬挂时，弹簧已经算过车头起伏和左右倾斜，这里只追加偏航
        float pitch = hasSuspension ? 0 : Mth.clamp(suspensionPitchVelocity, -0.08f, 0.08f);
        float roll = hasSuspension || lockZRot ? 0 : Mth.clamp(suspensionRollVelocity, -0.08f, 0.08f);
        float yaw = Mth.clamp(impactYawVelocity, -maxRotV, maxRotV);
        float damping = vehicle.onGround() ? angularDampingGround : angularDampingAir;
        impactYawVelocity = Math.abs(yaw) < 0.0001f ? 0 : yaw * damping;
        if (!hasSuspension) {
            suspensionPitchVelocity = Math.abs(pitch) < 0.0001f ? 0 : pitch * damping;
            suspensionRollVelocity = Math.abs(roll) < 0.0001f ? 0 : roll * damping;
        }
        if (pitch == 0 && yaw == 0 && roll == 0) {
            return;
        }
        Vec3 center = getCenterOfMass();
        vehicle.setYRot(vehicle.getYRot() - (float) Math.toDegrees(yaw));
        vehicle.setXRot(vehicle.getXRot() + (float) Math.toDegrees(pitch));
        vehicle.setZRot(vehicle.getZRot() + (float) Math.toDegrees(roll));
        vehicle.setPos(vehicle.position().add(center.subtract(getCenterOfMass())));
    }

    /**
     * 把一个 tick 拆成多个小步，每步根据轮子和底盘的接触情况计算车身升降、俯仰和侧倾
     * 车身一动，各轮的压缩量也会跟着变，下一步再据此计算弹力
     */
    private void motionBySuspension(List<SuspensionUnit<?>> suspensions,
                                    Map<VehicleCubeOBB.CubePoint, Double> bodySupports) {
        float mass = physicsInfo.mass;
        rotV = 0;
        VehicleCubeOBB cube = physicsCube();
        Quaternionf bodyRotation = vehicle.rotYXZ();
        Quaternionf yaw = new Quaternionf().rotateY((float) Math.toRadians(-vehicle.getYRot()));
        Quaternionf inverseYaw = new Quaternionf(yaw).invert();
        Vec3 centerLocal = getLocalCenterOfMass();
        Vector3f centerOffset = bodyRotation.transform(centerLocal.subtract(vehicle.centerOffset).toVector3f());
        Vec3 centerWorld = vehicle.position().add(vehicle.centerOffset).add(new Vec3(centerOffset));
        double inverseMass = 1.0 / mass;
        Vec3 inertia = inverseInertia();
        double inversePitchInertia = inertia.x;
        double inverseRollInertia = inertia.z;
        List<SuspensionContact> contacts = new ArrayList<>();
        double supportHeight = 0;
        double supportWeight = 0;
        for (SuspensionUnit<?> suspension : suspensions) {
            if (!suspension.isGrounded()) {
                continue;
            }
            // 悬挂轴倾斜时，车身竖直移动一格，轮子沿悬挂轴移动的距离会更长
            double travelPerVertical = 1 / -suspension.getSuspensionDirection().y;
            for (SuspensionUnit.SupportContact point : suspension.getSupportContacts()) {
                Vec3 support = point.position();
                Vector3f arm = inverseYaw.transform(support.subtract(centerWorld).toVector3f());
                contacts.add(new SuspensionContact(suspension, point.compression(), point.minCompression(),
                        point.maxCompression(), point.weight(), travelPerVertical,
                        -arm.z * travelPerVertical, arm.x * travelPerVertical));
                supportHeight += (support.y - centerWorld.y) * point.weight();
                supportWeight += point.weight();
            }
        }
        // 车轮接地时由减震器抑制摇晃，所有车轮悬空时才使用空气阻尼
        double angularRetention = contacts.isEmpty() ? angularDampingAir : 1;
        double pitchVelocity = inversePitchInertia == 0 ? 0 : suspensionPitchVelocity * angularRetention;
        double rollVelocity = inverseRollInertia == 0 ? 0 : suspensionRollVelocity * angularRetention;
        double pitchAcceleration = 0;
        double rollAcceleration = 0;
        if (!contacts.isEmpty()) {
            Vector3f acceleration = inverseYaw.transform(new Vector3f(velocity.x - velocityO.x, 0, velocity.z - velocityO.z));
            double leverY = supportHeight / supportWeight;
            // 给力臂留出最小高度，避免重心过低时出现加速低头、刹车抬头
            double responseLever = Math.max(-leverY, cube.height * 0.35);
            double rollStiffness = 0;
            double pitchStiffness = 0;
            for (SuspensionContact contact : contacts) {
                double stiffness = PhysicsHelper.forcePerTick(contact.unit.getData().getSpringStiffness()) * contact.weight;
                rollStiffness += stiffness * contact.rollArm * contact.rollArm;
                pitchStiffness += stiffness * contact.pitchArm * contact.pitchArm;
            }
            // 按弹簧刚度限制加速、刹车和转向造成的倾斜，坡面和碰撞产生的力矩单独计算
            double maxDrivePitchTorque = pitchStiffness * Math.toRadians(6);
            double drivePitchTorque = Mth.clamp(-mass * acceleration.z * responseLever * physicsInfo.suspensionResponse,
                    -maxDrivePitchTorque, maxDrivePitchTorque);
            pitchAcceleration = drivePitchTorque * inversePitchInertia;
            double maxDriveRollTorque = rollStiffness * Math.toRadians(8);
            double driveRollTorque = Mth.clamp(mass * acceleration.x * responseLever * physicsInfo.suspensionResponse,
                    -maxDriveRollTorque, maxDriveRollTorque);
            rollAcceleration = driveRollTorque * inverseRollInertia;
        }
        double verticalVelocity = velocity.y;
        List<BodySupportContact> bodyContacts = new ArrayList<>();
        for (var entry : bodySupports.entrySet()) {
            Vec3 point = new Vec3(entry.getKey().cachedWorldPos());
            Vector3f arm = inverseYaw.transform(point.subtract(centerWorld).toVector3f());
            double gap = point.y - entry.getValue();
            bodyContacts.add(new BodySupportContact(-arm.z, arm.x, gap));
        }
        List<SupportCorrection> corrections = new ArrayList<>();
        for (SuspensionContact contact : contacts) {
            corrections.add(new SupportCorrection(contact.verticalArm, contact.pitchArm, contact.rollArm,
                    contact.maxCompression - contact.compression, 0.05));
        }
        for (BodySupportContact contact : bodyContacts) {
            corrections.add(new SupportCorrection(1, contact.pitchArm, contact.rollArm, contact.gap, 0.03));
        }
        double[] impulses = new double[contacts.size()];
        double[] stopImpulses = new double[contacts.size()];
        double[] bodyImpulses = new double[bodyContacts.size()];
        double[] correctionImpulses = new double[corrections.size()];
        double dt = 1.0 / SUSPENSION_SUBSTEPS;
        double verticalDisplacement = 0;
        double pitchDisplacement = 0;
        double rollDisplacement = 0;
        boolean bodyGrounded = false;
        for (int substep = 0; substep < SUSPENSION_SUBSTEPS; substep++) {
            verticalVelocity -= G * dt;
            // 只在计算支撑力之前限制转速，避免事后限速让接触点重新陷入地面
            pitchVelocity = Mth.clamp(pitchVelocity + pitchAcceleration * dt, -0.08, 0.08);
            rollVelocity = Mth.clamp(rollVelocity + rollAcceleration * dt, -0.08, 0.08);
            Arrays.fill(impulses, 0);
            Arrays.fill(stopImpulses, 0);
            Arrays.fill(bodyImpulses, 0);
            // 一个轮子受力会改变其他轮子的速度，反复计算让各接触点相互协调
            for (int iteration = 0; iteration < 16; iteration++) {
                for (int i = 0; i < contacts.size(); i++) {
                    SuspensionContact contact = contacts.get(i);
                    double verticalArm = contact.verticalArm;
                    double pitchArm = contact.pitchArm;
                    double rollArm = contact.rollArm;
                    double stiffness = PhysicsHelper.forcePerTick(contact.unit.getData().getSpringStiffness()) * contact.weight;
                    double damping = PhysicsHelper.dampingPerTick(contact.unit.getData().getDamping()) * contact.weight;
                    double pointVelocity = verticalArm * verticalVelocity + pitchArm * pitchVelocity + rollArm * rollVelocity;
                    double inverseEffectiveMass = verticalArm * verticalArm * inverseMass + pitchArm * pitchArm * inversePitchInertia
                            + rollArm * rollArm * inverseRollInertia;
                    double contactCompression = contact.compression
                            - verticalArm * verticalDisplacement - pitchArm * pitchDisplacement - rollArm * rollDisplacement;
                    double compression = Mth.clamp(contactCompression,
                            contact.minCompression, contact.maxCompression);
                    // 用预计的压缩量计算弹力，扣除阻尼和这个子步已经施加的冲量
                    double velocityResponse = dt * (damping + dt * stiffness);
                    double residual = dt * stiffness * compression - velocityResponse * pointVelocity - impulses[i];
                    double nextImpulse = contactCompression < contact.minCompression ? 0
                            : Math.max(0, impulses[i] + residual / (1 + velocityResponse * inverseEffectiveMass));
                    double deltaImpulse = nextImpulse - impulses[i];
                    impulses[i] = nextImpulse;
                    verticalVelocity += deltaImpulse * verticalArm * inverseMass;
                    pitchVelocity += deltaImpulse * pitchArm * inversePitchInertia;
                    rollVelocity += deltaImpulse * rollArm * inverseRollInertia;

                    // 弹簧压到底后，限制接触点继续向下的速度
                    double minimumVelocity = Math.min(0,
                            (contactCompression - contact.maxCompression) / dt);
                    pointVelocity = verticalArm * verticalVelocity + pitchArm * pitchVelocity + rollArm * rollVelocity;
                    double nextStopImpulse = Math.max(0,
                            stopImpulses[i] + (minimumVelocity - pointVelocity) / inverseEffectiveMass);
                    double deltaStopImpulse = nextStopImpulse - stopImpulses[i];
                    stopImpulses[i] = nextStopImpulse;
                    verticalVelocity += deltaStopImpulse * verticalArm * inverseMass;
                    pitchVelocity += deltaStopImpulse * pitchArm * inversePitchInertia;
                    rollVelocity += deltaStopImpulse * rollArm * inverseRollInertia;
                }
                // 车底也能承重，允许它在剩余间隙内下落，贴地后就要托住
                for (int i = 0; i < bodyContacts.size(); i++) {
                    BodySupportContact contact = bodyContacts.get(i);
                    double pointVelocity = verticalVelocity + contact.pitchArm * pitchVelocity + contact.rollArm * rollVelocity;
                    double inverseEffectiveMass = inverseMass + contact.pitchArm * contact.pitchArm * inversePitchInertia
                            + contact.rollArm * contact.rollArm * inverseRollInertia;
                    double gap = contact.gap + verticalDisplacement
                            + contact.pitchArm * pitchDisplacement + contact.rollArm * rollDisplacement;
                    double minimumVelocity = gap >= 0 ? -gap / dt : 0;
                    double nextImpulse = Math.max(0,
                            bodyImpulses[i] + (minimumVelocity - pointVelocity) / inverseEffectiveMass);
                    double deltaImpulse = nextImpulse - bodyImpulses[i];
                    bodyImpulses[i] = nextImpulse;
                    verticalVelocity += deltaImpulse * inverseMass;
                    pitchVelocity += deltaImpulse * contact.pitchArm * inversePitchInertia;
                    rollVelocity += deltaImpulse * contact.rollArm * inverseRollInertia;
                }
            }
            // 已经陷入地面的部分逐步抬起，修正量只改变位置和姿态，不计入回弹速度
            double verticalCorrection = 0;
            double pitchCorrection = 0;
            double rollCorrection = 0;
            Arrays.fill(correctionImpulses, 0);
            for (int iteration = 0; iteration < 16; iteration++) {
                for (int i = 0; i < corrections.size(); i++) {
                    SupportCorrection contact = corrections.get(i);
                    double gap = contact.gap + contact.verticalArm * (verticalDisplacement + verticalVelocity * dt)
                            + contact.pitchArm * (pitchDisplacement + pitchVelocity * dt)
                            + contact.rollArm * (rollDisplacement + rollVelocity * dt);
                    double minimumVelocity = gap >= 0 ? -gap / dt
                            : Math.min(contact.maxSpeed, Math.max(0, -gap - BODY_CONTACT_SLOP) * 0.2 / dt);
                    double pointVelocity = contact.verticalArm * verticalCorrection
                            + contact.pitchArm * pitchCorrection + contact.rollArm * rollCorrection;
                    double inverseEffectiveMass = contact.verticalArm * contact.verticalArm * inverseMass
                            + contact.pitchArm * contact.pitchArm * inversePitchInertia
                            + contact.rollArm * contact.rollArm * inverseRollInertia;
                    double nextImpulse = Math.max(0,
                            correctionImpulses[i] + (minimumVelocity - pointVelocity) / inverseEffectiveMass);
                    double deltaImpulse = nextImpulse - correctionImpulses[i];
                    correctionImpulses[i] = nextImpulse;
                    verticalCorrection += deltaImpulse * contact.verticalArm * inverseMass;
                    pitchCorrection += deltaImpulse * contact.pitchArm * inversePitchInertia;
                    rollCorrection += deltaImpulse * contact.rollArm * inverseRollInertia;
                }
            }
            verticalDisplacement += (verticalVelocity + verticalCorrection) * dt;
            pitchDisplacement += (pitchVelocity + pitchCorrection) * dt;
            rollDisplacement += (rollVelocity + rollCorrection) * dt;
            for (double impulse : bodyImpulses) {
                bodyGrounded |= impulse > 1.0E-8;
            }
        }
        velocity.y = (float) (climbBlocked ? Math.min(verticalVelocity, 0) : verticalVelocity);
        suspensionPitchVelocity = (float) pitchVelocity;
        suspensionRollVelocity = (float) rollVelocity;
        Quaternionf step = new Quaternionf(yaw)
                .mul(new Quaternionf().rotationXYZ((float) pitchDisplacement, 0, (float) rollDisplacement))
                .mul(inverseYaw);
        Quaternionf rotation = step.mul(bodyRotation);
        setRotation(rotation);
        if (bodyGrounded && AllConfigs.common.selfRighting.get()
                && (Math.abs(Mth.wrapDegrees(vehicle.getXRot())) >= 75
                || Math.abs(Mth.wrapDegrees(vehicle.getZRot())) >= 75)) {
            vehicle.setXRot(0);
            vehicle.setZRot(0);
            suspensionPitchVelocity = 0;
            suspensionRollVelocity = 0;
        }
        // 实体原点和重心可能不重合，补偿旋转带来的偏移，让重心只按算出的高度升降
        Vector3f rotatedCenter = vehicle.rotYXZ().transform(centerLocal.subtract(vehicle.centerOffset).toVector3f());
        vehicle.setPos(vehicle.position().add(new Vec3(centerOffset.sub(rotatedCenter)))
                .add(0, verticalDisplacement, 0));
        vehicle.setOnGround(suspensionGrounded || bodyGrounded);
    }

    /**
     * 无悬挂载具靠车体接触点保持平衡，失去支撑时下落，重心偏出支撑范围时绕边缘倾倒
     */
    private void rotAndFallByGravity(List<VehicleCubeOBB.CubePoint> touchPoints, Vector3f[] axes, Vector3f force) {
        var physicsCube = vehicle.getMainCubeOBB();
        Vector3f velocity = this.velocity;
        try {
            // 加速度使得重心偏移
            Vector3f a = new Vector3f(velocity).sub(this.velocityO);
            Vector3f gravityCenter = physicsInfo.center.toVector3f();
            gravityCenter.add(a.mul((float) (physicsCube.height * 8)));
            // 升力影响
            if (force.y >= G * physicsInfo.mass) {
                velocity.y -= G;
                vehicle.setOnGround(false);
                return;
            }
            // 无任何接触，因转动惯量而继续转动，因重力而自由落体
            if (touchPoints.isEmpty()) {
                centerRot(gravityCenter, axes);
                rotV *= angularDampingAir;
                if (rotV < 0.001f) {
                    rotV = 0;
                }
                velocity.y -= G;
                vehicle.setOnGround(false);
                return;
            }
            vehicle.setOnGround(true);
            // 统计重力在三轴方向上的分力的出面上的接触点，取其局部坐标
            Vector3f gWorldDirection = new Vector3f(0, -1, 0);
            List<Vector3f> localForcePoints = touchPoints.stream()
                    .filter(point -> bodySupportAlignment(point, axes) > 0)
                    .filter(touchPoint -> {
                        BlockState blockState = touchPoint.cubePointContext.blockState();
                        if (isHalfBlock(blockState)) {
                            Vector3f worldPos = touchPoint.cachedWorldPos();
                            return worldPos.y <= touchPoint.cubePointContext.blockPos().y + 0.6f;
                        }
                        return true;
                    })
                    .map(VehicleCubeOBB.CubePoint::obbLocalPos)
                    .toList();
            // 重力方向在局部坐标系下的向量
            float gx = gWorldDirection.dot(axes[0]);
            float gy = gWorldDirection.dot(axes[1]);
            float gz = gWorldDirection.dot(axes[2]);
            Vector3f gLocalDirection = new Vector3f(gx, gy, gz);
            // 重力、受力点投影到重力为法向量的平面上
            Vector2f gc = getPlaneXY(gLocalDirection, gravityCenter);
            HashMap<Vector2f, Vector3f> points = new HashMap<>();
            for (Vector3f forcePoint : localForcePoints) {
                points.put(getPlaneXY(null, forcePoint), forcePoint);
            }
            if (localForcePoints.size() > 2) {
                localRotAxisStartO = localRotAxisStart;
                localRotAxisEndO = localRotAxisEnd;
                List<Vector2f> polygon = VectorUtil.convexHull(new ArrayList<>(points.keySet()));
                // 重心于支撑点闭包内，转动停止，自由落体停止
                if (VectorUtil.isPointInPolygon(gc, polygon)) {
                    velocity.y = Math.max(0, velocity.y);
                    rotV = 0;
                    climb(touchPoints);
                    if (!localForcePoints.stream().allMatch(localForcePoint -> localForcePoint.y < -physicsCube.obb().extents().y - 0.01)) {
                        Vector3f selfRot = new Vector3f();
                        physicsCube.selfRot().getEulerAnglesYXZ(selfRot);
                        // 保持静态倾斜的理论极限角度是半格高垫起车身边，再小则自动补正
                        double angleDepth = Math.toDegrees(Math.atan2(0.5, physicsCube.getDepth()));
                        double angleWidth = Math.toDegrees(Math.atan2(0.5, physicsCube.getWidth()));
                        boolean shouldRotUpdate = false;
                        if (Mth.abs(vehicle.getXRot()) < angleDepth - MAGIC_NUMBER / 10) {
                            vehicle.setXRot((float) Math.toDegrees(-selfRot.x));
                            shouldRotUpdate = true;
                        }
                        if (Mth.abs(vehicle.getZRot()) < angleWidth - MAGIC_NUMBER / 10) {
                            vehicle.setZRot((float) Math.toDegrees(-selfRot.z));
                            shouldRotUpdate = true;
                        }
                        if (shouldRotUpdate && rotTick > 0) {
                            vehicle.triggerPosRotUpdate();
                            rotTick -= 1;
                        }
                    }
                    if (AllConfigs.common.selfRighting.get()) {
                        if (Mth.abs(vehicle.getXRot()) >= 75 || Mth.abs(vehicle.getZRot()) >= 75) {
                            vehicle.setXRot(0);
                            vehicle.setZRot(0);
                        }
                    }
                    return;
                }
                // 重心已经偏出支撑范围，选离重心投影最近的边作为倾倒时的转轴
                float minDist = Float.MAX_VALUE;
                int minIdx = -1;
                for (int i = 0; i < polygon.size(); i++) {
                    int j = (i + 1) % polygon.size();
                    float d = VectorUtil.pointToSegmentDist(gc, polygon.get(i), polygon.get(j));
                    if (d < minDist) {
                        minDist = d;
                        minIdx = i;
                    }
                }
                if (minIdx == -1) {
                    return;
                }
                localRotAxisStart = points.get(polygon.get(minIdx));
                localRotAxisEnd = points.get(polygon.get((minIdx + 1) % polygon.size()));
            } else if (localForcePoints.size() == 2) {
                localRotAxisStart = localForcePoints.get(0);
                localRotAxisEnd = localForcePoints.get(1);
            } else if (localForcePoints.size() == 1) {
                // 从接触点到重心的向量，投影到支撑平面上
                Vector3f v = new Vector3f(gravityCenter).sub(localForcePoints.get(0));
                Vector3f vProj = new Vector3f(v).sub(new Vector3f(gLocalDirection).mul(v.dot(gLocalDirection)));
                float len = vProj.length();
                if (len < 0.0001f) {
                    rotV = 0;
                    return;
                }
                // 旋转轴在支撑平面内，垂直于vProj：axis = gLocal × vProj
                Vector3f axisDir = new Vector3f(gLocalDirection).cross(vProj).normalize();
                float axisHalfLen = 0.5f;
                localRotAxisStart = new Vector3f(axisDir).mul(axisHalfLen).add(localForcePoints.get(0));
                localRotAxisEnd = new Vector3f(axisDir).mul(-axisHalfLen).add(localForcePoints.get(0));
            } else {
                // 重力在三轴方向上的分力所对应三面无接触点，则无支持力，因转动惯量而继续转动，因重力而自由落体
                rotV *= angularDampingAir;
                if (rotV < 0.001f) rotV = 0;
                centerRot(gravityCenter, axes);
                velocity.y -= G;
                return;
            }
            checkDirection(gravityCenter);
            rotLoss(gc);
            localRotAxisVec = new Vector3f(localRotAxisEnd).sub(localRotAxisStart);
            // 基于力矩和转动惯量计算角加速度
            // 合力 = 重力 + 外部推力（force在局部坐标系下的投影）
            Vector3f netForceLocal = new Vector3f(gLocalDirection).mul(G * physicsInfo.mass);
            netForceLocal.add(force.dot(axes[0]), force.dot(axes[1]), force.dot(axes[2]));
            float torque = computeTorque(localRotAxisStart, localRotAxisEnd, gravityCenter, netForceLocal);
            float moi = computeMomentOfInertia(localRotAxisStart, localRotAxisEnd, physicsCube, physicsInfo.mass, gravityCenter);
            float angularAccel = moi > 0.001f ? torqueScale * torque / moi : 0;
            rotV = rotV * angularDampingGround + angularAccel;
            rotV = Math.min(rotV, maxRotV);
            rot(axes);
        } catch (Exception exception) {
            exception.printStackTrace();
        }
    }

    /**
     * 摩擦力影响
     */
    private void decelerationByFriction(List<VehicleCubeOBB.CubePoint> touchPoints) {
        Vec3 velocity = new Vec3(this.velocity);
        if (!touchPoints.isEmpty() || suspensionGrounded) {
            // 车轮接地时只减水平速度，让悬挂自行处理竖直回弹
            Vec3 frictionVelocity = suspensionGrounded ? new Vec3(velocity.x, 0, velocity.z) : velocity;
            Vec3 slowed = frictionVelocity.normalize()
                    .scale(Math.max(0, frictionVelocity.length() - PhysicsHelper.accelerationPerTick(physicsInfo.friction, physicsInfo.mass)));
            velocity = suspensionGrounded ? new Vec3(slowed.x, velocity.y, slowed.z) : slowed;
        }
        this.velocity.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
    }

    /**
     * 浮力影响
     */
    private Vec3 motionByBuoyancy() {
        submergedRatio = 0;
        if (physicsInfo.density <= 0 || physicsInfo.mass <= 0) {
            return Vec3.ZERO;
        }
        Vec3 velocity = new Vec3(this.velocity);
        VehicleCubeOBB physicsCube = physicsCube();
        OBB obb = physicsCube.obb();
        Vector3f[] axes = obb.getAxes();
        Vector3f extents = obb.extents();
        int samplesX = buoyancySamples(extents.x * 2);
        int samplesY = 16;
        int samplesZ = buoyancySamples(extents.z * 2);
        int sampleCount = samplesX * samplesY * samplesZ;
        double physicsCubeVolume = physicsCube.volume();
        double sampleVolume = physicsCubeVolume / sampleCount;
        double displacedVolume = 0;
        double displacedFluidMass = 0;
        for (int x = 0; x < samplesX; x++) {
            float localX = sampleCoordinate(extents.x, x, samplesX);
            for (int y = 0; y < samplesY; y++) {
                float localY = sampleCoordinate(extents.y, y, samplesY);
                for (int z = 0; z < samplesZ; z++) {
                    float localZ = sampleCoordinate(extents.z, z, samplesZ);
                    Vector3f worldPos = obb.localToWorld(new Vector3f(localX, localY, localZ), axes);
                    BlockPos blockPos = BlockPos.containing(worldPos.x, worldPos.y, worldPos.z);
                    FluidState fluidState = vehicle.level().getFluidState(blockPos);
                    if (fluidState.isEmpty()) {
                        continue;
                    }
                    double fluidSurface = blockPos.getY() + fluidState.getHeight(vehicle.level(), blockPos);
                    if (worldPos.y < fluidSurface) {
                        int fluidDensity = fluidState.getFluidType().getDensity(fluidState, vehicle.level(), blockPos);
                        if (fluidDensity > 0) {
                            displacedVolume += sampleVolume;
                            displacedFluidMass += sampleVolume * fluidDensity;
                        }
                    }
                }
            }
        }
        double buoyancyForce = G * physicsInfo.mass * displacedFluidMass / (physicsInfo.density * 1000.0 * physicsCubeVolume);
        double buoyancyAcceleration = buoyancyForce / physicsInfo.mass;
        submergedRatio = (float) (displacedVolume / physicsCubeVolume);
        double damping = Mth.clamp(1 - physicsInfo.liquidDamping * submergedRatio, 0, 1);
        velocity = velocity.scale(damping);
        if (buoyancyForce > 0) {
            velocity = new Vec3(velocity.x, velocity.y * 0.5, velocity.z);
        }
        velocity = velocity.add(0, buoyancyAcceleration, 0);
        this.velocity.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
        return new Vec3(0, buoyancyForce, 0);
    }

    private void rightInLiquid() {
        if (submergedRatio <= 0) {
            return;
        }
        // 浸入液体的体积越小，扶正作用越弱，离开液面时平滑减到零
        float liquidInfluence = Mth.sqrt(Mth.clamp(submergedRatio, 0, 1));
        rotV *= 1 - liquidInfluence * 0.2f;
        if (rotV < 0.001f) {
            rotV = 0;
        }
        vehicle.setXRot(rightInLiquid(vehicle.getXRot(), liquidInfluence));
        if (lockZRot) {
            vehicle.setZRot(0);
        } else {
            vehicle.setZRot(rightInLiquid(vehicle.getZRot(), liquidInfluence));
        }
    }

    /**
     * 后坐力影响
     */
    public void recoil(WeaponUnit weaponUnit, float recoil) {
        Vec3 fireDirection = weaponUnit.worldVec();
        if (vehicle.hasSuspension()) {
            if (!lockCenterRot) {
                Vector3f localFireDirection = new Quaternionf()
                        .rotateY(Math.toRadians(vehicle.getYRot()))
                        .transform(fireDirection.normalize().toVector3f());
                float impulse = 0.01f * recoil;
                suspensionPitchVelocity -= localFireDirection.z * impulse;
                if (!lockZRot) {
                    suspensionRollVelocity += localFireDirection.x * impulse;
                }
            }
        } else {
            OBB obb = vehicle.getMainCubeOBB().obb();
            Vector3f[] axes = obb.getAxes();
            Vector3f forceStartLocal = obb.worldToLocal(weaponUnit.worldPivotPosition().add(fireDirection.scale(5)).toVector3f(), axes);
            Vector3f forcePointLocal = obb.worldToLocal(weaponUnit.worldPivotPosition().toVector3f(), axes);
            // 从射击方向的前方指回炮口，得到车体坐标系下的后坐力方向
            Vector3f force = new Vector3f(forcePointLocal).sub(forceStartLocal);
            getPlaneXY(force, forcePointLocal);
            Optional<Vector3f> forceEdge = obb.clip(new Vector3f(obb.center()).add(fireDirection.normalize().scale(16).toVector3f().negate()), obb.center());
            if (forceEdge.isPresent()) {
                Vector3f forceEdgeLocal = obb.worldToLocal(forceEdge.get(), axes);
                Vec3 axis = new Vec3(-force.z, 0, force.x).add(forceEdgeLocal.x, 0, forceEdgeLocal.z);
                localRotAxisStart = axis.normalize().scale(5).toVector3f();
                localRotAxisEnd = axis.normalize().scale(-5).toVector3f();
                checkDirection(forcePointLocal);
                rotV = 0.05f * recoil;
                Vec3 lastPosition = vehicle.position();
                rot(axes);
                vehicle.setPos(lastPosition);
                // 只保留后坐力沿车身前后方向的分量
                force = force.normalize();
                double motion = force.dot(new Vector3f(0, 0, 1)) * 0.03 * recoil;
                vehicle.setDeltaMovement(vehicle.getDeltaMovement().add(new Vec3(axes[2]).scale(motion)));
            }
        }
    }

    /**
     * 两个牵引点相互远离时，给两车施加大小相等、方向相反的拉力冲量
     * 牵引点靠近时不施力，避免牵引绳反过来推车
     */
    public void applyTowImpulse(PhysicsEngine follower, Vec3 anchor, Vec3 otherAnchor) {
        double leaderMass = physicsInfo.mass;
        double followerMass = follower.physicsInfo.mass;
        if (!(leaderMass > 0) || !(followerMass > 0)
                || !Double.isFinite(leaderMass) || !Double.isFinite(followerMass)) {
            return;
        }
        Vec3 leaderVelocity = vehicle.getDeltaMovement();
        Vec3 followerVelocity = follower.vehicle.getDeltaMovement();
        Vec3 direction = anchor.subtract(otherAnchor).normalize();
        TowContact contact = towContact(anchor, direction);
        TowContact otherContact = follower.towContact(otherAnchor, direction);
        double separatingSpeed = leaderVelocity.subtract(followerVelocity).dot(direction)
                + contact.pitchArm * suspensionPitchVelocity + contact.rollArm * suspensionRollVelocity
                - otherContact.pitchArm * follower.suspensionPitchVelocity
                - otherContact.rollArm * follower.suspensionRollVelocity;
        if (separatingSpeed <= SPEED_EPSILON) {
            return;
        }
        double inverseEffectiveMass = 1 / leaderMass + 1 / followerMass
                + contact.pitchArm * contact.pitchArm * contact.inversePitchInertia
                + contact.rollArm * contact.rollArm * contact.inverseRollInertia
                + otherContact.pitchArm * otherContact.pitchArm * otherContact.inversePitchInertia
                + otherContact.rollArm * otherContact.rollArm * otherContact.inverseRollInertia;
        double impulse = separatingSpeed / inverseEffectiveMass;
        setVelocity(leaderVelocity.subtract(direction.scale(impulse / leaderMass)));
        follower.setVelocity(followerVelocity.add(direction.scale(impulse / followerMass)));
        suspensionPitchVelocity -= (float) (contact.pitchArm * contact.inversePitchInertia * impulse);
        suspensionRollVelocity -= (float) (contact.rollArm * contact.inverseRollInertia * impulse);
        follower.suspensionPitchVelocity += (float) (otherContact.pitchArm * otherContact.inversePitchInertia * impulse);
        follower.suspensionRollVelocity += (float) (otherContact.rollArm * otherContact.inverseRollInertia * impulse);
    }

    /**
     * 两个牵引点超出允许距离时把两车拉近，质量较小的一方移动得更多
     */
    public void limitDistance(PhysicsEngine other, Vec3 anchor, Vec3 otherAnchor, double maxDistance) {
        Vec3 separation = otherAnchor.subtract(anchor);
        double distance = separation.length();
        if (distance <= maxDistance || distance <= SPEED_EPSILON) {
            return;
        }
        double mass = physicsInfo.mass;
        double otherMass = other.physicsInfo.mass;
        if (!(mass > 0) || !(otherMass > 0) || !Double.isFinite(mass) || !Double.isFinite(otherMass)) {
            return;
        }
        Vec3 correction = separation.scale((distance - maxDistance) / distance);
        // 两车都在地面时，尽量只调整水平距离，避免把车拉离地面
        if (vehicle.onGround() && other.vehicle.onGround() && Math.abs(separation.y) < maxDistance) {
            double horizontalDistance = separation.horizontalDistance();
            double horizontalLimit = Math.sqrt(maxDistance * maxDistance - separation.y * separation.y);
            if (horizontalDistance > SPEED_EPSILON) {
                correction = separation.multiply(1, 0, 1)
                        .scale((horizontalDistance - horizontalLimit) / horizontalDistance);
            }
        }
        applyPositionCorrection(correction.scale(otherMass / (mass + otherMass)));
        other.applyPositionCorrection(correction.scale(-mass / (mass + otherMass)));
    }

    /**
     * 绕支点逐步转向目标方向，每次转动不超过 maxStep 弧度
     */
    public void alignDirection(Vec3 pivot, Vec3 direction, Vec3 targetDirection, double response, double maxStep) {
        if (direction.lengthSqr() < 1.0E-4 || targetDirection.lengthSqr() < 1.0E-4) {
            return;
        }
        Vec3 from = direction.normalize();
        Vec3 to = targetDirection.normalize();
        double angle = Math.acos(Mth.clamp(from.dot(to), -1, 1));
        if (angle <= SPEED_EPSILON) {
            return;
        }
        Quaternionf target = new Quaternionf().rotationTo(from.toVector3f(), to.toVector3f());
        rotateAround(pivot, new Quaternionf().slerp(target, (float) Math.min(response, maxStep / angle)));
    }

    private BodyContacts collectContacts(Vector3f[] axes, boolean withBodySupports) {
        vehicleContactPoints.clear();
        // 接触方块的采样点
        List<VehicleCubeOBB.CubePoint> touchPoints = new ArrayList<>();
        Map<BlockPos, List<AABB>> shapes = new HashMap<>();
        // 车体大OBB的表面采样点
        for (VehicleCubeOBB.CubePoint point : physicsCube().cubePoints()) {
            Vec3 position = new Vec3(point.worldPos(axes));
            BlockPos blockPos = BlockPos.containing(position);
            List<AABB> boxes = shapes.computeIfAbsent(blockPos, this::blockCollisionBoxes);
            for (AABB box : boxes) {
                if (box.contains(position)) {
                    point.cubePointContext.setBlockPos(Vec3.atBottomCenterOf(blockPos));
                    point.cubePointContext.setBlockState(vehicle.level().getBlockState(blockPos));
                    touchPoints.add(point);
                    break;
                }
            }
        }
        // 地形支撑
        Map<VehicleCubeOBB.CubePoint, Double> supports = withBodySupports
                ? collectBodySupports(axes) : new LinkedHashMap<>();
        // 载具支撑
        List<OBB> vehicleBoxes = getVehicleCollisionBoxes(OBB.toAABB(List.of(physicsCube().obb()))
                .inflate(BODY_CONTACT_RECOVERY));
        for (VehicleCubeOBB.CubePoint point : physicsCube().cubePoints()) {
            if (touchPoints.contains(point) || supports.containsKey(point)) {
                continue;
            }
            Vec3 position = new Vec3(point.cachedWorldPos());
            Optional<Vec3> support = bodySupportAlignment(point, axes) > 0
                    ? findVehicleSupport(vehicleBoxes, position.add(0, BODY_CONTACT_RECOVERY, 0),
                            position.add(0, -BODY_CONTACT_SKIN, 0)) : Optional.empty();
            if (support.isEmpty() && vehicleBoxes.stream().noneMatch(box -> box.contains(position))) {
                continue;
            }
            point.cubePointContext.setBlockPos(support.orElse(position).add(0, -1, 0));
            point.cubePointContext.setBlockState(null);
            touchPoints.add(point);
            vehicleContactPoints.add(point);
            if (withBodySupports && support.isPresent()) {
                supports.put(point, support.get().y);
            }
        }
        for (VehicleCubeOBB.CubePoint point : supports.keySet()) {
            if (!touchPoints.contains(point)) {
                touchPoints.add(point);
            }
        }
        Set<VehicleCubeOBB.CubePoint> blockContacts = new HashSet<>(touchPoints);
        // 兼容支撑
        MinecraftForge.EVENT_BUS.post(new VehicleCollectCollisionEvent(vehicle, touchPoints));
        supports.keySet().retainAll(touchPoints);
        if (withBodySupports) {
            for (VehicleCubeOBB.CubePoint point : touchPoints) {
                if (!blockContacts.contains(point) && bodySupportAlignment(point, axes) > 0) {
                    supports.putIfAbsent(point, (double) point.cachedWorldPos().y);
                }
            }
        }

        // 调试
//        touchPoints.forEach(p -> DebugUtil.particle(level(), new Vec3(p.worldPos(axes)), p.cubeFace()));
//        touchPoints.forEach(p -> {
//            BlockPos blockPos = p.cubePointContext.blockPos();
//            DebugUtil.particle(level(), new Vec3(blockPos.getX(), blockPos.getY(), blockPos.getZ()), p.cubeFace());
//        });

        return new BodyContacts(touchPoints, supports);
    }

    /**
     * 查找能托住车体的方块顶面，同一采样点有多个候选时取最高处
     */
    private Map<VehicleCubeOBB.CubePoint, Double> collectBodySupports(Vector3f[] axes) {
        Map<VehicleCubeOBB.CubePoint, Double> supports = new LinkedHashMap<>();
        Map<BlockPos, List<AABB>> shapes = new HashMap<>();
        for (VehicleCubeOBB.CubePoint point : physicsCube().cubePoints()) {
            if (bodySupportAlignment(point, axes) <= 0) {
                continue;
            }
            Vec3 position = new Vec3(point.worldPos(axes));
            BlockPos blockPos = BlockPos.containing(position.x, position.y - BODY_CONTACT_SKIN, position.z);
            List<AABB> boxes = shapes.computeIfAbsent(blockPos, this::blockCollisionBoxes);
            double supportHeight = Double.NEGATIVE_INFINITY;
            for (AABB box : boxes) {
                double gap = position.y - box.maxY;
                if (position.x >= box.minX && position.x <= box.maxX
                        && position.z >= box.minZ && position.z <= box.maxZ
                        && gap <= BODY_CONTACT_SKIN
                        && (gap >= -BODY_CONTACT_RECOVERY || point.cubeFace() == VehicleCubeOBB.CubeFace.BOTTOM)) {
                    supportHeight = Math.max(supportHeight, box.maxY);
                }
            }
            if (supportHeight != Double.NEGATIVE_INFINITY
                    && isOpenSupportSurface(new Vec3(position.x, supportHeight, position.z))) {
                supports.put(point, supportHeight);
                point.cubePointContext.setBlockPos(Vec3.atBottomCenterOf(blockPos));
                point.cubePointContext.setBlockState(vehicle.level().getBlockState(blockPos));
            }
        }
        return supports;
    }

    private Map<Vec3, List<WallContact>> collectWallContacts(List<VehicleCubeOBB.CubePoint> touchPoints, Vector3f[] axes) {
        Map<Vec3, List<WallContact>> walls = new LinkedHashMap<>();
        VehicleCubeOBB cube = physicsCube();
        boolean fastFall = !vehicle.hasSuspension() && vehicle.deltaMovementO.y < -HARD_IMPACT_SPEED;
        for (VehicleCubeOBB.CubePoint point : touchPoints) {
            VehicleCubeOBB.CubeFace face = point.cubeFace();
            boolean groundOnly = face == VehicleCubeOBB.CubeFace.BOTTOM || face == VehicleCubeOBB.CubeFace.TOP
                    || (!climbBlocked && point.obbLocalPos().y < -cube.height * 0.5 + cube.spaceY);
            if (vehicleContactPoints.contains(point) || (groundOnly && !fastFall)) {
                continue;
            }
            Vec3 position = new Vec3(point.cachedWorldPos());
            Vec3 normal = Vec3.ZERO;
            double depth = 0;
            // 从上个位置沿本次位移找出撞到的方块面，斜撞时才能保留沿墙滑动的速度
            if (point.cubePointContext.blockState() != null) {
                BlockPos pos = BlockPos.containing(point.cubePointContext.blockPos());
                AABB box = new AABB(0, 0, 0, 1, isHalfBlock(point.cubePointContext.blockState()) ? 0.5 : 1, 1);
                BlockHitResult hit = AABB.clip(List.of(box), position.subtract(vehicle.deltaMovementO), position, pos);
                if (hit != null) {
                    // 高速下落时保留方块顶面的接触，沿法线修正穿透和下落速度
                    if (hit.getDirection().getAxis() == Direction.Axis.Y && !(fastFall && hit.getDirection() == Direction.UP)) {
                        continue;
                    }
                    BlockState adjacent = vehicle.level().getBlockState(pos.relative(hit.getDirection()));
                    if (adjacent.isSolid() && (!isHalfBlock(adjacent) || hit.getLocation().y < pos.getY() + 0.5)) {
                        continue;
                    }
                    normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                    depth = hit.getLocation().subtract(position).dot(normal);
                }
            }
            if (groundOnly && normal.y == 0) {
                continue;
            }
            if (normal == Vec3.ZERO) {
                boolean lateral = face == VehicleCubeOBB.CubeFace.LEFT || face == VehicleCubeOBB.CubeFace.RIGHT;
                int sign = face == VehicleCubeOBB.CubeFace.LEFT || face == VehicleCubeOBB.CubeFace.FRONT ? -1 : 1;
                normal = new Vec3(axes[lateral ? 0 : 2]).multiply(sign, 0, sign).normalize();
            }
            if (normal != Vec3.ZERO) {
                walls.computeIfAbsent(normal, key -> new ArrayList<>()).add(new WallContact(position, face, depth));
            }
        }
        return walls;
    }

    /**
     * 判断采样点所在的面是否朝下，返回值越接近 1，朝向越接近竖直向下
     */
    private static double bodySupportAlignment(VehicleCubeOBB.CubePoint point, Vector3f[] axes) {
        return switch (point.cubeFace()) {
            case LEFT -> -axes[0].y;
            case RIGHT -> axes[0].y;
            case FRONT -> -axes[2].y;
            case BACK -> axes[2].y;
            case TOP -> -axes[1].y;
            case BOTTOM -> axes[1].y;
        };
    }

    private boolean canSuspensionClimb(List<VehicleCubeOBB.CubePoint> touchPoints, double bottomHeight) {
        List<VehicleCubeOBB.CubePoint> obstacles = touchPoints.stream()
                .filter(point -> point.cubeFace() != VehicleCubeOBB.CubeFace.TOP)
                .filter(point -> contactSurfaceHeight(point) > bottomHeight + BODY_CONTACT_SLOP)
                .toList();
        if (obstacles.isEmpty()) {
            // 离开障碍且车轮接地后，下一次爬坡才重新计算起点
            if (suspensionGrounded) {
                climbStartHeight = Double.NaN;
            }
            return true;
        }
        if (Double.isNaN(climbStartHeight)) {
            climbStartHeight = vehicle.getSuspensionUnits().stream()
                    .filter(SuspensionUnit::isGrounded)
                    .flatMap(unit -> unit.getSupportContacts().stream())
                    .mapToDouble(contact -> contact.position().y)
                    .min().orElse(Double.NaN);
            // 找不到车轮支撑点时，不能从空中开始爬坡
            if (Double.isNaN(climbStartHeight)) {
                return false;
            }
        }
        // 整次爬坡的高度上限以起步时最低的轮下支撑点为准，避免沿墙反复抬升
        double ceiling = climbStartHeight + Math.max(1, vehicle.getStructureLength() * 0.6);
        Map<BlockPos, Boolean> climbable = new HashMap<>();
        for (VehicleCubeOBB.CubePoint point : obstacles) {
            BlockPos pos = BlockPos.containing(point.cubePointContext.blockPos());
            if (climbable.computeIfAbsent(pos, block -> hasReachableClimbSurface(block, ceiling))) {
                continue;
            }
            climbBlocked = true;
            return false;
        }
        return true;
    }

    private boolean hasReachableClimbSurface(BlockPos pos, double ceiling) {
        double surface = pos.getY();
        // 沿同一列向上找连续方块的顶面，顶面上方还要留得下整个车身
        double clearance = Math.max(BODY_CONTACT_SKIN, physicsCube().height);
        AABB column = new AABB(pos.getX(), surface, pos.getZ(), pos.getX() + 1,
                Math.max(surface + 1, ceiling + clearance), pos.getZ() + 1);
        List<AABB> boxes = getBlockCollisionBoxes(column);
        boxes.sort(Comparator.comparingDouble(box -> box.minY));
        for (AABB box : boxes) {
            if (box.minY > surface + BODY_CONTACT_SLOP) {
                return box.minY >= surface + clearance - BODY_CONTACT_SLOP;
            }
            surface = Math.max(surface, box.maxY);
            if (surface > ceiling + BODY_CONTACT_SLOP) {
                return false;
            }
        }
        return surface > pos.getY();
    }

    private static double contactSurfaceHeight(VehicleCubeOBB.CubePoint point) {
        return point.cubePointContext.blockPos().y + (isHalfBlock(point.cubePointContext.blockState()) ? 0.5 : 1);
    }

    /**
     * 检查支撑点正上方的一小段空间是否为空，排除相邻方块之间的内部接触面
     */
    public boolean isOpenSupportSurface(Vec3 position) {
        return getBlockCollisionBoxes(new AABB(position.x - BODY_CONTACT_SLOP,
                position.y + BODY_CONTACT_SLOP, position.z - BODY_CONTACT_SLOP,
                position.x + BODY_CONTACT_SLOP, position.y + BODY_CONTACT_SKIN,
                position.z + BODY_CONTACT_SLOP)).isEmpty();
    }

    public static boolean isHalfBlock(BlockState blockState) {
        if (blockState == null) {
            return false;
        }
        if (blockState.getBlock() instanceof SlabBlock) {
            return blockState.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
        }
        return blockState.hasProperty(BlockStateProperties.HALF);
    }

    /**
     * 持续顶住障碍时，在受撞面附近寻找可以撞碎的方块
     */
    private void destroyWall(VehicleCubeOBB.CubeFace face, Vec3 normal) {
        VehicleCubeOBB physicsCube = physicsCube();
        Level level = vehicle.level();
        boolean normalAlongX = Math.abs(normal.x) >= Math.abs(normal.z);
        Set<BlockPos> blocksToDestroy = new HashSet<>();
        for (VehicleCubeOBB.CubePoint cubePoint : physicsCube.cubePointsByFace.get(face)) {
            if (cubePoint.obbLocalPos().y > -physicsCube.getHeight() / 2 + physicsCube.spaceY) {
                Vec3 pos = new Vec3(cubePoint.cachedWorldPos());
                BlockPos blockPos = BlockPos.containing(pos);
                for (int vertical = -1; vertical <= 1; vertical++) {
                    for (int horizontal = -1; horizontal <= 1; horizontal++) {
                        blocksToDestroy.add(blockPos.offset(normalAlongX ? 0 : horizontal, vertical, normalAlongX ? horizontal : 0));
                    }
                }
            }
        }
        for (BlockPos blockPos : blocksToDestroy) {
            BlockState blockState = level.getBlockState(blockPos);
            float hardness = blockState.getDestroySpeed(level, blockPos);
            if (!blockState.isAir() && hardness >= 0 && hardness < 50.0F) {
                level.destroyBlock(blockPos, false, vehicle);
            }
        }
    }

    public List<AABB> getBlockCollisionBoxes(AABB bounds) {
        List<AABB> boxes = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            for (AABB box : blockCollisionBoxes(pos)) {
                if (box.intersects(bounds)) {
                    boxes.add(box);
                }
            }
        }
        return boxes;
    }

    private List<AABB> blockCollisionBoxes(BlockPos pos) {
        BlockState state = vehicle.level().getBlockState(pos);
        if (!state.isSolid()) {
            return List.of();
        }
        double height = isHalfBlock(state) ? 0.5 : 1;
        return List.of(new AABB(pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1, pos.getY() + height, pos.getZ() + 1));
    }

    private List<OBB> getVehicleCollisionBoxes(AABB bounds) {
        if (!vehicle.collision || vehicle.noPhysics) {
            return List.of();
        }
        List<OBB> boxes = new ArrayList<>();
        for (AbstractVehicle other : vehicle.level().getEntitiesOfClass(AbstractVehicle.class, bounds,
                other -> other != vehicle && other.collision && !other.noPhysics
                        && !vehicle.isPassengerOfSameVehicle(other))) {
            other.getMainCubeOBB().update(other);
            boxes.add(other.getMainCubeOBB().obb());
        }
        return boxes;
    }

    /**
     * 从起点沿探测线寻找其他载具上最近的支撑点，跳过侧壁和被方块挡住的表面
     */
    public Optional<Vec3> findVehicleSupport(Vec3 start, Vec3 end) {
        return findVehicleSupport(getVehicleCollisionBoxes(new AABB(start, end).inflate(BODY_CONTACT_SKIN)), start, end);
    }

    private Optional<Vec3> findVehicleSupport(List<OBB> boxes, Vec3 start, Vec3 end) {
        Vec3 nearest = null;
        for (OBB box : boxes) {
            if (box.embeddingDepth(start) > BODY_CONTACT_SLOP) {
                continue;
            }
            Optional<Vector3f> hit = box.clip(start.toVector3f(), end.toVector3f());
            if (hit.isEmpty()) {
                continue;
            }
            Vec3 position = new Vec3(hit.get());
            int face = box.embeddingFace(position);
            Vec3 normal = new Vec3(box.getAxes()[Math.abs(face) - 1]).scale(face > 0 ? 1 : -1);
            if (normal.y <= 0.25 || end.subtract(start).dot(normal) >= 0 || !isOpenSupportSurface(position)) {
                continue;
            }
            if (nearest == null || start.distanceToSqr(position) < start.distanceToSqr(nearest)) {
                nearest = position;
            }
        }
        return Optional.ofNullable(nearest);
    }

    /**
     * 法线从碰撞面指向本车，other 为空时表示撞上固定墙面
     * 先阻止双方继续靠近，再用摩擦减小沿接触面的滑动速度
     */
    private boolean resolveImpact(Vec3 point, Vec3 normal, PhysicsEngine other) {
        ImpactAxis contact = impactAxis(point, normal);
        ImpactAxis opposite = other == null ? null : other.impactAxis(point, normal);
        double speed = contact.speed - (opposite == null ? 0 : opposite.speed);
        // 两个接触点正在远离或相对静止时，不再施加冲量
        if (speed >= -SPEED_EPSILON) {
            return false;
        }
        double restitution = speed < -HARD_IMPACT_SPEED ? (other == null ? bounce : Math.min(bounce, other.bounce)) : 0;
        double impulse = -(1 + restitution) * speed
                / (contact.inverseEffectiveMass + (opposite == null ? 0 : opposite.inverseEffectiveMass));
        applyImpact(normal, contact, impulse);
        if (other != null) {
            other.applyImpact(normal, opposite, -impulse);
        }
        // 法向冲量会改变车身转速，算摩擦前要重新求接触点沿切线的速度
        Vec3 tangent = new Vec3(-normal.z, 0, normal.x);
        contact = impactAxis(point, tangent);
        opposite = other == null ? null : other.impactAxis(point, tangent);
        double slip = contact.speed - (opposite == null ? 0 : opposite.speed);
        double limit = IMPACT_FRICTION * impulse;
        double friction = Mth.clamp(-slip / (contact.inverseEffectiveMass
                + (opposite == null ? 0 : opposite.inverseEffectiveMass)), -limit, limit);
        applyImpact(tangent, contact, friction);
        if (other != null) {
            other.applyImpact(tangent, opposite, -friction);
        }
        return true;
    }

    private ImpactAxis impactAxis(Vec3 point, Vec3 direction) {
        VehicleCubeOBB cube = physicsCube();
        Vec3 center = getCenterOfMass();
        // 重心设在底盘下方时，用车体中心的高度计算力臂，避免撞低墙时车头反而上扬
        if (physicsInfo.center.y < -cube.height * 0.5) {
            center = new Vec3(center.x, cube.obb().center().y, center.z);
        }
        // 先算出冲量绕重心的力臂，再按车头朝向分解为俯仰、偏航和侧倾三个分量
        Vec3 arm = point.subtract(center).cross(direction).yRot((float) Math.toRadians(vehicle.getYRot()));
        Vec3 response = arm.multiply(inverseInertia());
        // 接触点的速度包括整车平移的速度和车身转动带来的速度
        double speed = velocity.dot(direction.toVector3f()) + arm.x * suspensionPitchVelocity
                + arm.y * impactYawVelocity + arm.z * suspensionRollVelocity;
        return new ImpactAxis(response, 1.0 / physicsInfo.mass + arm.dot(response), speed);
    }

    private void applyImpact(Vec3 direction, ImpactAxis contact, double impulse) {
        double change = impulse / physicsInfo.mass;
        velocity.add(direction.scale(change).toVector3f());
        suspensionPitchVelocity += (float) (contact.angularResponse.x * impulse);
        impactYawVelocity += (float) (contact.angularResponse.y * impulse);
        suspensionRollVelocity += (float) (contact.angularResponse.z * impulse);
        // 横向速度变化越大，轮胎越难立即把行驶方向拉回车头朝向
        double lateral = direction.yRot((float) Math.toRadians(vehicle.getYRot())).x * change;
        impactSlip = Math.min(1, impactSlip + (float) Math.abs(lateral) * 4);
    }

    private Vec3 motionBySuspensionImpact(Vec3 velocity, List<VehicleCubeOBB.CubePoint> contacts, Vector3f[] axes) {
        if (contacts.isEmpty() || physicsInfo.mass <= 0) {
            return velocity;
        }
        double mass = physicsInfo.mass;
        double inverseMass = 1 / mass;
        Vec3 inertia = inverseInertia();
        double inversePitchInertia = inertia.x;
        double inverseRollInertia = inertia.z;
        Quaternionf yaw = new Quaternionf().rotateY((float) Math.toRadians(-vehicle.getYRot()));
        Quaternionf inverseYaw = new Quaternionf(yaw).invert();
        Vec3 centerWorld = getCenterOfMass();
        Vec3 normal = new Vec3(axes[1]).normalize();
        List<SuspensionImpactContact> constraints = new ArrayList<>();
        for (VehicleCubeOBB.CubePoint contact : new LinkedHashSet<>(contacts)) {
            Vec3 arm = new Vec3(contact.cachedWorldPos()).subtract(centerWorld);
            Vector3f torque = inverseYaw.transform(arm.cross(normal).toVector3f());
            double inverseEffectiveMass = inverseMass + torque.x * torque.x * inversePitchInertia
                    + torque.z * torque.z * inverseRollInertia;
            constraints.add(new SuspensionImpactContact(torque.x, torque.z, inverseEffectiveMass));
        }
        double pitchVelocity = inversePitchInertia == 0 ? 0 : suspensionPitchVelocity;
        double rollVelocity = inverseRollInertia == 0 ? 0 : suspensionRollVelocity;
        double[] impulses = new double[constraints.size()];
        // 只阻止接触点继续向地面运动，允许车身绕支点转动、重心继续下落
        for (int iteration = 0; iteration < 32; iteration++) {
            double maxChange = 0;
            for (int i = 0; i < constraints.size(); i++) {
                SuspensionImpactContact contact = constraints.get(i);
                double pointVelocity = velocity.dot(normal)
                        + contact.pitchArm * pitchVelocity + contact.rollArm * rollVelocity;
                double nextImpulse = Math.max(0, impulses[i] - pointVelocity / contact.inverseEffectiveMass);
                double deltaImpulse = nextImpulse - impulses[i];
                impulses[i] = nextImpulse;
                velocity = velocity.add(normal.scale(deltaImpulse * inverseMass));
                pitchVelocity += deltaImpulse * contact.pitchArm * inversePitchInertia;
                rollVelocity += deltaImpulse * contact.rollArm * inverseRollInertia;
                maxChange = Math.max(maxChange, Math.abs(deltaImpulse) * contact.inverseEffectiveMass);
            }
            if (maxChange < 1.0E-7) {
                break;
            }
        }
        suspensionPitchVelocity = (float) pitchVelocity;
        suspensionRollVelocity = (float) rollVelocity;
        return velocity;
    }

    private TowContact towContact(Vec3 anchor, Vec3 direction) {
        if (!vehicle.hasSuspension() || lockCenterRot) {
            return new TowContact(0, 0, 0, 0);
        }
        Vec3 inertia = inverseInertia();
        Vector3f torque = new Quaternionf().rotateY((float) Math.toRadians(vehicle.getYRot()))
                .transform(anchor.subtract(getCenterOfMass()).cross(direction).toVector3f());
        return new TowContact(torque.x, torque.z, inertia.x, inertia.z);
    }

    private Vec3 getLocalCenterOfMass() {
        VehicleCubeOBB cube = physicsCube();
        return cube.offset().add(new Vec3(cube.selfRot().transform(physicsInfo.center.toVector3f())));
    }

    public Vec3 getCenterOfMass() {
        return vehicle.position().add(vehicle.centerOffset).add(new Vec3(vehicle.rotYXZ()
                .transform(getLocalCenterOfMass().subtract(vehicle.centerOffset).toVector3f())));
    }

    /**
     * 按长方体估算车身绕三个轴的转动惯量，重心偏移也计入其中
     * 返回倒数，锁定的轴取零，冲量就不会改变该轴的角速度
     */
    private Vec3 inverseInertia() {
        if (lockCenterRot) {
            return Vec3.ZERO;
        }
        VehicleCubeOBB cube = physicsCube();
        Vec3 center = physicsInfo.center;
        double x = cube.width * cube.width + 12 * center.x * center.x;
        double y = cube.height * cube.height + 12 * center.y * center.y;
        double z = cube.depth * cube.depth + 12 * center.z * center.z;
        double scale = 12.0 / physicsInfo.mass;
        return new Vec3(scale / Math.max(0.01, y + z), scale / Math.max(0.01, x + z),
                lockZRot ? 0 : scale / Math.max(0.01, x + y));
    }

    /**
     * 将车体视为长方体，先计算转轴穿过重心时的转动惯量
     * 再按实际转轴到重心的距离补上偏移带来的惯量
     */
    private float computeMomentOfInertia(Vector3f axisStart, Vector3f axisEnd, VehicleCubeOBB cube, float mass, Vector3f com) {
        float w = (float) cube.getWidth();
        float h = (float) cube.getHeight();
        float d = (float) cube.getDepth();
        float Ix = mass / 12f * (h * h + d * d);
        float Iy = mass / 12f * (w * w + d * d);
        float Iz = mass / 12f * (w * w + h * h);
        Vector3f axis = new Vector3f(axisEnd).sub(axisStart).normalize();
        float I_center = Ix * axis.x * axis.x + Iy * axis.y * axis.y + Iz * axis.z * axis.z;
        Vector3f r = new Vector3f(com).sub(axisStart);
        Vector3f projOnAxis = new Vector3f(axis).mul(r.dot(axis));
        Vector3f perp = new Vector3f(r).sub(projOnAxis);
        float distSq = perp.lengthSquared();
        return I_center + mass * distSq;
    }

    /**
     * 取合力产生的力矩沿转轴的分量，只返回大小，转动方向由转轴两端的顺序决定
     * 计算式为 |(r × F) · axis|
     */
    private float computeTorque(Vector3f axisStart, Vector3f axisEnd, Vector3f com, Vector3f netForceLocal) {
        Vector3f r = new Vector3f(com).sub(axisStart);
        Vector3f torqueVec = r.cross(netForceLocal);
        Vector3f axis = new Vector3f(axisEnd).sub(axisStart).normalize();
        return Math.abs(torqueVec.dot(axis));
    }

    private void centerRot(Vector3f center, Vector3f[] axes) {
        if (lockCenterRot) {
            return;
        }
        if (localRotAxisVec != null) {
            // 离地后把原来的转轴移到重心，沿用先前的转速
            localRotAxisStart = new Vector3f(center).sub(localRotAxisVec);
            localRotAxisEnd = new Vector3f(center).add(localRotAxisVec);
            // 用重力方向判断车身向哪边转
            Vector3f g = new Vector3f(0, -1, 0);
            float gx = g.dot(axes[0]);
            float gy = g.dot(axes[1]);
            float gz = g.dot(axes[2]);
            Vector3f gLocal = new Vector3f(gx, gy, gz);
            getPlaneXY(gLocal, center);
            checkDirection(center);
            rot(axes);
        }
    }

    private void rotLoss(Vector2f rotToPoint) {
        if (localRotAxisStartO == null || localRotAxisEndO == null) {
            return;
        }
        Vector2f v1 = getPlaneXY(null, localRotAxisStart);
        Vector2f v2 = getPlaneXY(null, localRotAxisEnd);
        Vector2f v3 = getPlaneXY(null, localRotAxisStartO);
        Vector2f v4 = getPlaneXY(null, localRotAxisEndO);
        Function<Vector2f[], Vector2f> getPerp = (arr) -> {
            Vector2f a = arr[0], b = arr[1];
            Vector2f ab = new Vector2f(b).sub(a);
            Vector2f ap = new Vector2f(rotToPoint).sub(a);
            float t = ap.dot(ab) / ab.dot(ab);
            Vector2f proj = new Vector2f(a).add(new Vector2f(ab).mul(t));
            return new Vector2f(rotToPoint).sub(proj);
        };
        Vector2f perp1 = getPerp.apply(new Vector2f[]{v1, v2});
        Vector2f perp2 = getPerp.apply(new Vector2f[]{v3, v4});
        if (perp1.lengthSquared() == 0 || perp2.lengthSquared() == 0) {
            return;
        }
        float cosTheta = perp1.dot(perp2) / (perp1.length() * perp2.length());
        cosTheta = Math.max(-1.0f, Math.min(1.0f, cosTheta));
        float angleRad = Math.acos(cosTheta);
        // 支撑边变化后，若倾倒方向改变超过 90 度，就把转速减半
        if (angleRad > Math.PI / 2) {
            rotV *= 0.5f;
        }
    }

    private void rot(Vector3f[] axes) {
        if (localRotAxisStart == null || localRotAxisEnd == null || rotV == 0) {
            return;
        }
        var physicsCube = vehicle.getMainCubeOBB();
        Vec3 pRot = new Vec3(rotateAroundAxis(vehicle.position().toVector3f(),
                physicsCube.obb().localToWorld(localRotAxisStart, axes),
                physicsCube.obb().localToWorld(localRotAxisEnd, axes),
                rotV));
        Quaternionf q = new Quaternionf(stepRot).mul(vehicle.rotYXZ());
        if (!setRotation(q)) {
            return;
        }
        rotTick = 10;
        vehicle.setPos(pRot);
    }

    private void checkDirection(Vector3f localRotToPoint) {
        // 调整转轴两端的顺序，让正角速度对应车身自然倾倒的方向
        Vector3f v1 = new Vector3f(localRotAxisStart).sub(localRotToPoint);
        Vector3f v2 = new Vector3f(localRotAxisEnd).sub(localRotToPoint);
        if (v1.cross(v2).dot(planeSupport) < 0) {
            Vector3f tmp = localRotAxisEnd;
            localRotAxisEnd = localRotAxisStart;
            localRotAxisStart = tmp;
        }
    }

    /**
     * 绕世界坐标中的支点转动车身，再平移实体，让支点留在原处
     */
    public void rotateAround(Vec3 pivot, Quaternionf step) {
        Quaternionf rotation = vehicle.rotYXZ();
        Vec3 origin = vehicle.position().add(vehicle.centerOffset);
        Vector3f localPivot = new Quaternionf(rotation).invert().transform(pivot.subtract(origin).toVector3f());
        float oldXRot = vehicle.getXRot();
        float oldYRot = vehicle.getYRot();
        float oldZRot = vehicle.getZRot();
        if (!setRotation(new Quaternionf(step).mul(rotation))) {
            return;
        }
        vehicle.afterVehicleRot(Mth.wrapDegrees(vehicle.getXRot() - oldXRot),
                Mth.wrapDegrees(vehicle.getYRot() - oldYRot), Mth.wrapDegrees(vehicle.getZRot() - oldZRot));
        Vec3 rotatedPivot = origin.add(new Vec3(vehicle.rotYXZ().transform(localPivot)));
        applyPositionCorrection(pivot.subtract(rotatedPivot));
    }

    private Vector3f rotateAroundAxis(Vector3f point, Vector3f a, Vector3f b, float radians) {
        Vector3f axis = new Vector3f(b).sub(a).normalize();
        stepRot = new Quaternionf().fromAxisAngleRad(axis, radians);
        Vector3f relative = new Vector3f(point).sub(a);
        stepRot.transform(relative);
        return relative.add(a);
    }

    private Vector2f getPlaneXY(Vector3f support, Vector3f point) {
        if (support != null) {
            // 用给定的法线建立投影平面，后续传入空值时沿用这组坐标轴
            planeSupport = new Vector3f(support).normalize();
            Vector3f tmp = new Vector3f(1, 0, 0);
            planeU = tmp.cross(planeSupport).normalize();
            planeV = new Vector3f(planeSupport).cross(planeU).normalize();
        }
        // 分别求出点在平面两条坐标轴上的投影
        Vector3f projected = new Vector3f(point).sub(new Vector3f(planeSupport).mul(point.dot(planeSupport)));
        return new Vector2f(projected.dot(planeU), projected.dot(planeV));
    }

    private static int buoyancySamples(float size) {
        return Mth.clamp(Mth.ceil(size * 2), 1, 8);
    }

    private static float sampleCoordinate(float extent, int sample, int sampleCount) {
        return -extent + extent * 2 * (sample + 0.5f) / sampleCount;
    }

    private static float rightInLiquid(float angle, float liquidInfluence) {
        // 倾角大时快速回正，接近水平时放慢，同时保留最小转角以免迟迟无法回正
        float rightingStep = Mth.clamp(Math.abs(Mth.wrapDegrees(angle)) * 0.2f, 1.5f, 6.0f) * liquidInfluence;
        return Mth.approachDegrees(angle, 0, rightingStep);
    }

    public VehicleCubeOBB physicsCube() {
        return vehicle.getMainCubeOBB();
    }

    public float getImpactSlip() {
        return impactSlip;
    }

    /**
     * 修正车身位置后立即更新碰撞盒和乘员位置，防止两者落后一帧
     */
    public void applyPositionCorrection(Vec3 movement) {
        vehicle.setPos(vehicle.position().add(movement));
        vehicle.updateOBBs();
        vehicle.setBoundingBox(vehicle.makeBoundingBox());
        vehicle.getPassengers().forEach(vehicle::positionRider);
        vehicle.hasImpulse = true;
    }

    /**
     * 外部约束改变车速时，同时更新实体和物理引擎记录的速度
     */
    public void setVelocity(Vec3 velocity) {
        vehicle.setDeltaMovement(velocity);
        this.velocity.set(velocity.toVector3f());
        vehicle.hasImpulse = true;
    }

    private boolean setRotation(Quaternionf rotation) {
        Vector3f euler = rotation.getEulerAnglesYXZ(new Vector3f());
        if (!Float.isFinite(euler.x) || !Float.isFinite(euler.y) || !Float.isFinite(euler.z)) {
            return false;
        }
        vehicle.setXRot((float) Math.toDegrees(euler.x));
        vehicle.setYRot(-(float) Math.toDegrees(euler.y));
        vehicle.setZRot(lockZRot ? 0 : (float) Math.toDegrees(euler.z));
        return true;
    }

}

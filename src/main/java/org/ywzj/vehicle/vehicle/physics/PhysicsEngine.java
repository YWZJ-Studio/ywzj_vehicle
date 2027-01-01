package org.ywzj.vehicle.vehicle.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.DamageSystem;
import org.ywzj.vehicle.vehicle.part.SuspensionUnit;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;
import org.ywzj.vehicle.vehicle.pojo.PhysicsInfo;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.*;

public class PhysicsEngine {

    public static final double MAGIC_NUMBER = .943;
    public static float G = PhysicsHelper.GRAVITY / PhysicsHelper.TICKS_PER_SECOND_SQUARED;
    public static final double BODY_CONTACT_SLOP = 0.002;
    private static final double SPEED_EPSILON = 1.0E-6;
    private static final double IMPACT_FRICTION = 0.25;
    private static final double SLIDE_FRICTION_SCALE = 5;
    public static final double HARD_IMPACT_SPEED = 0.5;
    public final AbstractVehicle vehicle;
    public PhysicsInfo physicsInfo;
    public float bounce = 0.05f;
    public float angularDampingGround = 0.88f;
    public float angularDampingAir = 0.96f;
    public float torqueScale = 4.0f;
    public float maxRotV = 0.3f;
    private final CollisionQuery collisions;
    private final RigidSupport rigid;
    private final Vector3f driveReference = new Vector3f();
    private final List<Impulse> impulses = new ArrayList<>();
    private Vec3 slideVelocity = Vec3.ZERO;
    public boolean lockZRot;
    private boolean suspensionGrounded;
    private Vec3 supportNormal = Vec3.ZERO;
    private Vec3 frameVelocity = Vec3.ZERO;
    private float suspensionPitchVelocity;
    private float suspensionRollVelocity;
    private float wheelYawVelocity;
    private float impactYawVelocity;
    private float impactSlip;
    private float submergedRatio;
    public int stuckTick;

    private record Impulse(Vec3 linear, Vec3 angular, double remaining) {}
    public record BodyContacts(List<VehicleCubeOBB.CubePoint> touchPoints, Map<VehicleCubeOBB.CubePoint, Double> supports, Map<VehicleCubeOBB.CubePoint, VehicleHit> vehicles) {}
    public record VehicleBox(AbstractVehicle vehicle, OBB box) {}
    public record VehicleHit(AbstractVehicle vehicle, Vec3 position, Vec3 normal) {}
    public record SuspensionImpactContact(double pitchArm, double rollArm, double inverseEffectiveMass) {}
    public record ImpactAxis(Vec3 angularResponse, double inverseEffectiveMass, double speed) {}
    public record WallContact(Vec3 point, VehicleCubeOBB.CubeFace face, double depth) {}
    public record TowContact(double pitchArm, double rollArm, double inversePitchInertia, double inverseRollInertia) {}

    public PhysicsEngine(AbstractVehicle vehicle) {
        this.vehicle = vehicle;
        this.physicsInfo = new PhysicsInfo();
        this.collisions = new CollisionQuery(vehicle);
        this.rigid = new RigidSupport(this);
    }

    public void tick(Vec3 appliedForce) {
        VehicleCubeOBB cube = physicsCube();
        List<SuspensionUnit<?>> suspensions = vehicle.getSuspensionUnits();
        boolean hasSuspension = vehicle.hasSuspension();
        cube.refresh(vehicle);
        Vector3f[] axes = cube.obb().getAxes();
        collisions.climbBlocked = false;
        BodyContacts contacts = collisions.collectContacts(axes, hasSuspension && vehicle.collision);
        Map<Vec3, List<WallContact>> walls = Map.of();
        if (vehicle.collision) {
            // 先尝试爬坡，抬升后重新采样，避免把能越过的台阶当成墙
            if (hasSuspension && climb(contacts.touchPoints)) {
                cube.refresh(vehicle);
                contacts = collisions.collectContacts(axes, true);
            }
            walls = collisions.collectWallContacts(contacts.touchPoints, axes);
            // 高速撞击时按最深的接触点沿法线退回
            Vec3 correction = Vec3.ZERO;
            for (var entry : walls.entrySet()) {
                if (vehicle.deltaMovementO.dot(entry.getKey()) < -HARD_IMPACT_SPEED) {
                    double depth = entry.getValue().stream().mapToDouble(WallContact::depth).max().orElse(0);
                    if (depth > 0) {
                        correction = correction.add(entry.getKey().scale(depth + CollisionQuery.BODY_CONTACT_SKIN));
                    }
                }
            }
            if (correction.lengthSqr() > 0) {
                vehicle.setPos(vehicle.position().add(correction));
                cube.refresh(vehicle);
                contacts = collisions.collectContacts(axes, hasSuspension);
            }
        }
        suspensionGrounded = false;
        Vector3f velocity = vehicle.getDeltaMovement().toVector3f();
        for (SuspensionUnit<?> suspension : suspensions) {
            suspension.simulate();
            suspensionGrounded |= suspension.isGrounded();
        }
        supportNormal = Vec3.ZERO;
        AbstractVehicle carrier = findCarrier(contacts, suspensions, axes);
        if (vehicle.isPassenger() || carrier != null && VehicleSupport.isSupportedBy(carrier, vehicle)) {
            carrier = null;
        }
        Vec3 contactVelocity = VehicleSupport.contactVelocity(vehicle, carrier);
        boolean sameSupport = carrier != null && VehicleSupport.isSupportedBy(vehicle, carrier);
        // 先将世界速度换算为接触面的相对速度，再求碰撞和摩擦，避免共同速度产生阻力。
        if (frameVelocity != Vec3.ZERO || contactVelocity != Vec3.ZERO) {
            Vec3 change = frameVelocity.subtract(contactVelocity);
            Vector3f delta = change.toVector3f();
            velocity.add(delta);
            driveReference.add(delta);
            if (sameSupport && hasSuspension) {
                slideVelocity = slideVelocity.add(change.x, 0, change.z);
            }
        }
        if (vehicle.collision) {
            motionByImpact(velocity, contacts.touchPoints, axes, walls);
        }
        if (slideVelocity != Vec3.ZERO) {
            slideVelocity = hasSuspension ? getSlideVelocity(new Vec3(velocity)) : Vec3.ZERO;
        }
        double grip = decelerationByFriction(velocity, contacts.touchPoints);
        double buoyancy = motionByBuoyancy(velocity, axes);
        Vector3f acceleration = new Vector3f(velocity).sub(driveReference);
        if (hasSuspension) {
            motionBySuspension(velocity, acceleration, suspensions, contacts.supports, grip);
        } else {
            applyImpulses(velocity, null);
            Vec3 force = appliedForce.scale(1.0 / PhysicsHelper.TICKS_PER_SECOND_SQUARED).add(0, buoyancy, 0);
            rigid.solve(contacts.touchPoints, axes, velocity, acceleration, force.toVector3f());
        }
        rightInLiquid();
        rotateByImpact(hasSuspension);
        // 换支撑时不再随原支撑体移动。水平位移已在原参考系积分，悬挂的竖直位移则在新参考系积分。
        if (!sameSupport || !vehicle.onGround()) {
            Vec3 offset = hasSuspension ? new Vec3(frameVelocity.x, contactVelocity.y, frameVelocity.z) : frameVelocity;
            if (offset.lengthSqr() > SPEED_EPSILON * SPEED_EPSILON) {
                applyPositionCorrection(offset);
            }
        }
        if (!vehicle.onGround()) {
            velocity.add(contactVelocity.toVector3f());
            carrier = null;
            contactVelocity = Vec3.ZERO;
        }
        frameVelocity = contactVelocity;
        commitVelocity(new Vec3(velocity));
        VehicleSupport.setCarrier(vehicle, carrier);
    }

    private AbstractVehicle findCarrier(BodyContacts contacts, List<SuspensionUnit<?>> suspensions, Vector3f[] axes) {
        if (!suspensionGrounded && contacts.vehicles.isEmpty()) {
            return null;
        }
        Map<AbstractVehicle, List<Vec3>> normals = new LinkedHashMap<>();
        int total = 0;
        if (suspensionGrounded) {
            for (SuspensionUnit<?> suspension : suspensions) {
                if (suspension.isGrounded()) {
                    VehicleHit hit = suspension.getSupportHit();
                    if (hit != null) normals.computeIfAbsent(hit.vehicle, k -> new ArrayList<>()).add(hit.normal);
                    total++;
                }
            }
        } else if (!contacts.vehicles.isEmpty()) {
            for (VehicleCubeOBB.CubePoint point : contacts.touchPoints) {
                if (CollisionQuery.bodySupportAlignment(point, axes) > 0) {
                    VehicleHit hit = contacts.vehicles.get(point);
                    if (hit != null) normals.computeIfAbsent(hit.vehicle, k -> new ArrayList<>()).add(hit.normal);
                    total++;
                }
            }
        }
        for (var entry : normals.entrySet()) {
            if (entry.getValue().size() * 2 > total) {
                // 只合并同一支撑体的接触法线，其他接触仍参与支撑占比判断。
                supportNormal = entry.getValue().stream().reduce(Vec3.ZERO, Vec3::add).normalize();
                return entry.getKey();
            }
        }
        return null;
    }

    public boolean climb(List<VehicleCubeOBB.CubePoint> touchPoints) {
        return collisions.climb(touchPoints, suspensionGrounded);
    }

    private void motionByImpact(Vector3f motion, List<VehicleCubeOBB.CubePoint> touchPoints, Vector3f[] axes,
                                Map<Vec3, List<WallContact>> walls) {
        VehicleCubeOBB physicsCube = vehicle.getMainCubeOBB();
        boolean hasSuspension = vehicle.hasSuspension();
        WallContact stuckContact = null;
        Vec3 stuckNormal = Vec3.ZERO;
        Vec3 initialVelocity = new Vec3(motion);
        // 把法线相同的采样点合并，在平均位置施加一次冲量，避免重复计算同一次撞击
        for (var entry : walls.entrySet()) {
            // 撞地只修正穿透和下落速度，不参与撞墙冲量和破墙判定
            if (entry.getKey().y > 0) {
                continue;
            }
            List<WallContact> contacts = entry.getValue();
            Vec3 point = contacts.stream().map(WallContact::point).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / contacts.size());
            if (physicsInfo.mass > 0 && resolveImpact(point, entry.getKey(), motion, null, null)) {
                stuckContact = contacts.get(0);
                stuckNormal = entry.getKey();
            }
        }
        Vec3 velocity = new Vec3(motion);
        List<VehicleCubeOBB.CubePoint> bottomContacts = hasSuspension ? new ArrayList<>() : List.of();
        Vec3 up = new Vec3(axes[1]).normalize();
        for (var point : touchPoints) {
            var face = point.cubeFace();
            if (face != VehicleCubeOBB.CubeFace.TOP && face != VehicleCubeOBB.CubeFace.BOTTOM) {
                continue;
            }
            if (velocity.y > -0.1 && point.obbLocalPos().y < -physicsCube.obb().extents().y - 0.01) {
                continue;
            }
            double speed = velocity.dot(up);
            if (face == VehicleCubeOBB.CubeFace.TOP) {
                velocity = speed > 0 ? VectorUtil.projectToPlane(velocity, axes, 0, 2)
                        : velocity.subtract(up.scale(speed)).add(up.scale(-bounce));
            } else if (hasSuspension) {
                bottomContacts.add(point);
            } else {
                if (speed < 0) {
                    velocity = VectorUtil.projectToPlane(velocity, axes, 0, 2);
                }
                if (velocity.dot(up) < 0.1f) {
                    velocity = rigid.supportVelocity(point, velocity, up);
                }
            }
        }
        velocity = motionBySuspensionImpact(velocity, bottomContacts, axes);
        // 高速撞击或无法越障时，去掉朝向接触面的速度，保留切向分量
        for (Vec3 normal : walls.keySet()) {
            double outwardSpeed = velocity.dot(normal);
            if (outwardSpeed < 0 && (collisions.climbBlocked || vehicle.deltaMovementO.dot(normal) < -HARD_IMPACT_SPEED)) {
                velocity = velocity.subtract(normal.scale(outwardSpeed));
            }
        }
        if (!hasSuspension && collisions.containsCenter()) {
            velocity = velocity.add(0, 0.1, 0);
        }
        if (stuckContact == null) {
            stuckTick = Math.max(stuckTick - 1, 0);
        } else {
            if (++stuckTick == 10) {
                if (physicsInfo.canDestroyBlock && AllConfigs.common.canDestroyBlock.get()) {
                    collisions.destroyWall(stuckContact.face, stuckNormal);
                }
                stuckTick -= 2;
            }
            // 碰撞造成的姿态变化已经算过，调整上帧速度的参考值，避免悬挂再把撞墙当成刹车
            driveReference.add(velocity.subtract(initialVelocity).toVector3f());
        }
        motion.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
        double velocityDiff = initialVelocity.length() - velocity.length();
        if (velocityDiff > 0.5) {
            DamageSystem.impactHurt(velocityDiff, vehicle);
        }
    }

    /**
     * 处理载具之间的水平碰撞，载具上下叠放时的支撑另行计算
     */
    public void push(PhysicsEngine other) {
        if (!vehicle.collision || !other.vehicle.collision || vehicle.noPhysics || other.vehicle.noPhysics
                || vehicle.isPassengerOfSameVehicle(other.vehicle)
                || VehicleSupport.isSupportedBy(vehicle, other.vehicle) || VehicleSupport.isSupportedBy(other.vehicle, vehicle)) {
            return;
        }
        physicsCube().refresh(vehicle);
        other.physicsCube().refresh(other.vehicle);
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
        Vector3f velocity = vehicle.getDeltaMovement().toVector3f();
        Vector3f otherVelocity = other.vehicle.getDeltaMovement().toVector3f();
        if (resolveImpact(hit.point(), hit.normal().scale(-1), velocity, other, otherVelocity)) {
            setVelocity(new Vec3(velocity));
            other.setVelocity(new Vec3(otherVelocity));
        } else {
            driveReference.set(velocity);
            other.driveReference.set(otherVelocity);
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
        float yaw = Mth.clamp(impactYawVelocity, -maxRotV, maxRotV);
        float damping = vehicle.onGround() ? angularDampingGround : angularDampingAir;
        impactYawVelocity = Math.abs(yaw) < 0.0001f ? 0 : yaw * damping;
        // 有悬挂时三个轴都已按子步积分
        if (hasSuspension) {
            return;
        }
        float pitch = Mth.clamp(suspensionPitchVelocity, -0.08f, 0.08f);
        float roll = lockZRot ? 0 : Mth.clamp(suspensionRollVelocity, -0.08f, 0.08f);
        suspensionPitchVelocity = Math.abs(pitch) < 0.0001f ? 0 : pitch * damping;
        suspensionRollVelocity = Math.abs(roll) < 0.0001f ? 0 : roll * damping;
        if (pitch == 0 && yaw == 0 && roll == 0) {
            return;
        }
        Vec3 center = getCenterOfMass();
        vehicle.setYRot(vehicle.getYRot() - (float) Math.toDegrees(yaw));
        vehicle.setXRot(vehicle.getXRot() + (float) Math.toDegrees(pitch));
        vehicle.setZRot(vehicle.getZRot() + (float) Math.toDegrees(roll));
        vehicle.setPos(vehicle.position().add(center.subtract(getCenterOfMass())));
    }

    private void motionBySuspension(Vector3f velocity, Vector3f acceleration, List<SuspensionUnit<?>> suspensions,
                                    Map<VehicleCubeOBB.CubePoint, Double> bodySupports, double grip) {
        float mass = physicsInfo.mass;
        rigid.stop();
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
        SuspensionSolver solver = new SuspensionSolver(inverseMass, inertia);
        solver.friction = grip;
        double supportHeight = 0;
        double supportWeight = 0;
        double rollStiffness = 0;
        double pitchStiffness = 0;
        for (SuspensionUnit<?> suspension : suspensions) {
            if (!suspension.isGrounded()) {
                continue;
            }
            // 悬挂轴倾斜时，车身竖直移动一格，轮子沿悬挂轴移动的距离会更长
            double travelPerVertical = 1 / -suspension.getSuspensionDirection().y;
            for (SuspensionUnit.SupportContact point : suspension.getSupportContacts()) {
                Vec3 support = point.position();
                Vector3f arm = inverseYaw.transform(support.subtract(centerWorld).toVector3f());
                double pitchArm = -arm.z * travelPerVertical;
                double rollArm = arm.x * travelPerVertical;
                double stiffness = PhysicsHelper.forcePerTick(suspension.getData().getSpringStiffness()) * point.weight();
                double damping = PhysicsHelper.dampingPerTick(suspension.getData().getDamping()) * point.weight();
                solver.addSpring(travelPerVertical, pitchArm, rollArm, arm.y, point.compression(),
                        point.minCompression(), point.maxCompression(), stiffness, damping);
                rollStiffness += stiffness * rollArm * rollArm;
                pitchStiffness += stiffness * pitchArm * pitchArm;
                supportHeight += (support.y - centerWorld.y) * point.weight();
                supportWeight += point.weight();
            }
        }
        // 车轮接地时由减震器抑制摇晃，所有车轮悬空时才使用空气阻尼
        double angularRetention = supportWeight == 0 ? angularDampingAir : 1;
        solver.velocity.pitch = inversePitchInertia == 0 ? 0 : suspensionPitchVelocity * angularRetention;
        solver.velocity.roll = inverseRollInertia == 0 ? 0 : suspensionRollVelocity * angularRetention;
        double pitchAcceleration = 0;
        double rollAcceleration = 0;
        if (supportWeight > 0) {
            acceleration.y = 0;
            inverseYaw.transform(acceleration);
            double leverY = supportHeight / supportWeight;
            // 给力臂留出最小高度，避免重心过低时出现加速低头、刹车抬头
            double responseLever = Math.max(-leverY, cube.height * 0.35);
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
        solver.velocity.y = velocity.y;
        solver.velocity.yaw = impactYawVelocity;
        for (var entry : bodySupports.entrySet()) {
            Vec3 point = new Vec3(entry.getKey().cachedWorldPos());
            Vector3f arm = inverseYaw.transform(point.subtract(centerWorld).toVector3f());
            double gap = point.y - entry.getValue();
            solver.addBody(-arm.z, arm.x, arm.y, gap);
        }
        // 只把外力引起的滑移交给接地点，避免重复计算驾驶力矩
        if (slideVelocity != Vec3.ZERO) {
            Vector3f slide = inverseYaw.transform(slideVelocity.toVector3f());
            solver.velocity.x = slide.x;
            solver.velocity.z = slide.z;
            velocity.sub(slideVelocity.toVector3f());
        }
        applyImpulses(velocity, solver);
        solver.solve(G, pitchAcceleration, rollAcceleration, BODY_CONTACT_SLOP);
        if (solver.velocity.x != 0 || solver.velocity.z != 0) {
            slideVelocity = new Vec3(yaw.transform(new Vector3f((float) solver.velocity.x, 0, (float) solver.velocity.z)));
            velocity.add(slideVelocity.toVector3f());
            impactSlip = Math.max(impactSlip, Math.min(1, (float) Math.abs(solver.velocity.x) * 4));
        } else {
            slideVelocity = Vec3.ZERO;
        }
        impactYawVelocity = (float) solver.velocity.yaw;
        velocity.y = (float) (collisions.climbBlocked ? Math.min(solver.velocity.y, 0) : solver.velocity.y);
        suspensionPitchVelocity = (float) solver.velocity.pitch;
        suspensionRollVelocity = (float) solver.velocity.roll;
        float yawStep = Mth.clamp((float) solver.displacement.yaw, -maxRotV, maxRotV);
        Quaternionf step = new Quaternionf(yaw)
                .mul(new Quaternionf().rotationYXZ(yawStep, (float) solver.displacement.pitch, (float) solver.displacement.roll))
                .mul(inverseYaw);
        Quaternionf rotation = step.mul(bodyRotation);
        setRotation(rotation);
        if (solver.bodyGrounded && AllConfigs.common.selfRighting.get()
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
                .add(0, solver.displacement.y, 0));
        vehicle.setOnGround(suspensionGrounded || solver.bodyGrounded);
    }

    /**
     * 摩擦力影响
     */
    private double decelerationByFriction(Vector3f motion, List<VehicleCubeOBB.CubePoint> touchPoints) {
        double deceleration = PhysicsHelper.accelerationPerTick(physicsInfo.friction, physicsInfo.mass);
        double grip = deceleration * SLIDE_FRICTION_SCALE;
        if (touchPoints.isEmpty() && !suspensionGrounded) {
            return grip / G;
        }
        // 车轮接地时只减水平速度，让悬挂自行处理竖直回弹
        Vec3 velocity = new Vec3(motion);
        Vec3 sliding = velocity.subtract(slideVelocity);
        if (suspensionGrounded) {
            sliding = new Vec3(sliding.x, 0, sliding.z);
        }
        double speed = sliding.length();
        // 行驶中按速度占比分配附着，给持续侧滑保留摩擦力
        double totalSpeed = speed + slideVelocity.length();
        double drag = totalSpeed > 0 ? speed * Math.min(1, deceleration / totalSpeed) : 0;
        Vec3 slowed = sliding.normalize().scale(speed - drag).add(slideVelocity);
        motion.set((float) slowed.x, suspensionGrounded ? motion.y : (float) slowed.y, (float) slowed.z);
        return Math.max(0, grip - drag) / G;
    }

    /**
     * 浮力影响
     */
    private double motionByBuoyancy(Vector3f motion, Vector3f[] axes) {
        submergedRatio = 0;
        if (physicsInfo.density <= 0 || physicsInfo.mass <= 0) {
            return 0;
        }
        Vec3 velocity = new Vec3(motion);
        VehicleCubeOBB physicsCube = physicsCube();
        OBB obb = physicsCube.obb();
        Vector3f extents = obb.extents();
        int samplesX = buoyancySamples(extents.x * 2);
        int samplesY = 16;
        int samplesZ = buoyancySamples(extents.z * 2);
        int sampleCount = samplesX * samplesY * samplesZ;
        double physicsCubeVolume = physicsCube.volume();
        double sampleVolume = physicsCubeVolume / sampleCount;
        double displacedVolume = 0;
        double displacedFluidMass = 0;
        Level level = vehicle.level();
        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
        long[] positions = new long[samplesZ];
        FluidState[] fluids = new FluidState[samplesZ];
        Vector3f center = obb.center();
        for (int x = 0; x < samplesX; x++) {
            float localX = sampleCoordinate(extents.x, x, samplesX);
            for (int y = 0; y < samplesY; y++) {
                float localY = sampleCoordinate(extents.y, y, samplesY);
                float rowX = center.x + axes[0].x * localX + axes[1].x * localY;
                float rowY = center.y + axes[0].y * localX + axes[1].y * localY;
                float rowZ = center.z + axes[0].z * localX + axes[1].z * localY;
                for (int z = 0; z < samplesZ; z++) {
                    float localZ = sampleCoordinate(extents.z, z, samplesZ);
                    float worldY = rowY + axes[2].y * localZ;
                    blockPos.set(rowX + axes[2].x * localZ, worldY, rowZ + axes[2].z * localZ);
                    long pos = blockPos.asLong();
                    if (y == 0 || positions[z] != pos) {
                        positions[z] = pos;
                        fluids[z] = level.getFluidState(blockPos);
                    }
                    FluidState fluidState = fluids[z];
                    if (fluidState.isEmpty()) {
                        continue;
                    }
                    double fluidSurface = blockPos.getY() + fluidState.getHeight(level, blockPos);
                    if (worldY < fluidSurface) {
                        int fluidDensity = fluidState.getFluidType().getDensity(fluidState, level, blockPos);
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
        if (slideVelocity != Vec3.ZERO && damping < 1) {
            slideVelocity = slideVelocity.scale(damping);
        }
        if (buoyancyForce > 0) {
            velocity = new Vec3(velocity.x, velocity.y * 0.5, velocity.z);
        }
        velocity = velocity.add(0, buoyancyAcceleration, 0);
        motion.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
        return buoyancyForce;
    }

    private void rightInLiquid() {
        if (submergedRatio <= 0) {
            return;
        }
        // 浸入液体的体积越小，扶正作用越弱，离开液面时平滑减到零
        float liquidInfluence = Mth.sqrt(Mth.clamp(submergedRatio, 0, 1));
        rigid.damp(1 - liquidInfluence * 0.2f);
        if (vehicle.getXRot() == 0 && vehicle.getZRot() == 0) {
            return;
        }
        Vec3 center = getCenterOfMass();
        vehicle.setXRot(rightInLiquid(vehicle.getXRot(), liquidInfluence));
        if (lockZRot) {
            vehicle.setZRot(0);
        } else {
            vehicle.setZRot(rightInLiquid(vehicle.getZRot(), liquidInfluence));
        }
        vehicle.setPos(vehicle.position().add(center.subtract(getCenterOfMass())));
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

    /** 支撑约束负责法向响应，单向距离约束只消除切平面内的分离运动。 */
    public void limitDistanceOnSupport(Vec3 separation, double maxDistance) {
        if (supportNormal.lengthSqr() == 0) {
            return;
        }
        double height = separation.dot(supportNormal);
        Vec3 tangent = separation.subtract(supportNormal.scale(height));
        double distance = tangent.length();
        if (distance <= SPEED_EPSILON) {
            return;
        }

        double limit = Math.sqrt(Math.max(0, maxDistance * maxDistance - height * height));
        Vec3 axis = tangent.scale(1 / distance);
        Vec3 velocity = vehicle.getDeltaMovement();
        // 速度以每刻位移计，剩余自由行程内允许继续分离。
        double excessSpeed = velocity.dot(axis) - Math.max(0, limit - distance);
        if (excessSpeed > SPEED_EPSILON) {
            setVelocity(velocity.subtract(axis.scale(excessSpeed)));
        }

        // 当多个约束无法同时满足时，只消除本刻新增的超长量，避免静止时产生位移。
        if (distance <= limit) {
            return;
        }
        Vec3 movement = vehicle.position().subtract(vehicle.position(0));
        Vec3 tangentMove = movement.subtract(supportNormal.scale(movement.dot(supportNormal)));
        double excess = distance - Math.max(limit, tangent.subtract(tangentMove).length());
        if (excess > SPEED_EPSILON) {
            applyPositionCorrection(axis.scale(-excess));
        }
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

    public boolean isOpenSupportSurface(Vec3 position) {
        return collisions.isOpenSupportSurface(position);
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

    public List<AABB> getBlockCollisionBoxes(AABB bounds) {
        return collisions.getBlockCollisionBoxes(bounds);
    }

    public List<VehicleBox> getSuspensionBoxes(AABB bounds) {
        return collisions.getSuspensionBoxes(bounds);
    }

    /**
     * 从起点沿探测线寻找其他载具上最近的支撑点，跳过侧壁和被方块挡住的表面
     */
    public Optional<Vec3> findVehicleSupport(Vec3 start, Vec3 end) {
        return findVehicleSupportHit(start, end).map(VehicleHit::position);
    }

    public Optional<VehicleHit> findVehicleSupportHit(Vec3 start, Vec3 end) {
        return collisions.findVehicleSupportHit(start, end);
    }

    public Optional<VehicleHit> findVehicleSupportHit(List<VehicleBox> boxes, Vec3 start, Vec3 end) {
        return collisions.findVehicleSupportHit(boxes, start, end);
    }

    /**
     * 法线从碰撞面指向本车，other 为空时表示撞上固定墙面
     * 先阻止双方继续靠近，再用摩擦减小沿接触面的滑动速度
     */
    private boolean resolveImpact(Vec3 point, Vec3 normal, Vector3f velocity, PhysicsEngine other, Vector3f otherVelocity) {
        ImpactAxis contact = impactAxis(point, normal, velocity);
        ImpactAxis opposite = other == null ? null : other.impactAxis(point, normal, otherVelocity);
        double speed = contact.speed - (opposite == null ? 0 : opposite.speed);
        // 两个接触点正在远离或相对静止时，不再施加冲量
        if (speed >= -SPEED_EPSILON) {
            return false;
        }
        double restitution = speed < -HARD_IMPACT_SPEED ? (other == null ? bounce : Math.min(bounce, other.bounce)) : 0;
        double impulse = -(1 + restitution) * speed
                / (contact.inverseEffectiveMass + (opposite == null ? 0 : opposite.inverseEffectiveMass));
        applyImpact(velocity, normal, contact.angularResponse, impulse);
        if (other != null) {
            other.applyImpact(otherVelocity, normal, opposite.angularResponse, -impulse);
        }
        // 法向冲量会改变车身转速，算摩擦前要重新求接触点沿切线的速度
        Vec3 tangent = new Vec3(-normal.z, 0, normal.x);
        contact = impactAxis(point, tangent, velocity);
        opposite = other == null ? null : other.impactAxis(point, tangent, otherVelocity);
        double slip = contact.speed - (opposite == null ? 0 : opposite.speed);
        double limit = IMPACT_FRICTION * impulse;
        double friction = Mth.clamp(-slip / (contact.inverseEffectiveMass
                + (opposite == null ? 0 : opposite.inverseEffectiveMass)), -limit, limit);
        applyImpact(velocity, tangent, contact.angularResponse, friction);
        if (other != null) {
            other.applyImpact(otherVelocity, tangent, opposite.angularResponse, -friction);
        }
        return true;
    }

    public JointAxis jointAxis(PhysicsEngine other, Vec3 anchor, Vec3 otherAnchor, Vec3 direction) {
        return new JointAxis(other, anchor, otherAnchor, direction);
    }

    /** 挂点固定期间复用力臂和有效质量，每轮重算相对速度 */
    public final class JointAxis {

        private final PhysicsEngine other;
        private final Vec3 anchor;
        private final Vec3 otherAnchor;
        private final Vec3 direction;
        private final Vec3 arm;
        private final Vec3 otherArm;
        public final double inverseEffectiveMass;

        private JointAxis(PhysicsEngine other, Vec3 anchor, Vec3 otherAnchor, Vec3 direction) {
            this.other = other;
            this.anchor = anchor;
            this.otherAnchor = otherAnchor;
            this.direction = direction;
            arm = impactArm(anchor, direction);
            otherArm = other.impactArm(otherAnchor, direction);
            inverseEffectiveMass = inverseEffectiveMass(arm) + other.inverseEffectiveMass(otherArm);
        }

        public double relativeSpeed() {
            return other.pointSpeed(other.vehicle.getDeltaMovement().toVector3f(), direction, otherArm)
                    - pointSpeed(vehicle.getDeltaMovement().toVector3f(), direction, arm);
        }

        public void apply(double impulse) {
            applyPairImpulse(other, anchor, otherAnchor, direction.scale(impulse));
        }
    }

    private double inverseEffectiveMass(Vec3 arm) {
        return 1.0 / physicsInfo.mass + arm.dot(arm.multiply(inverseInertia()));
    }

    public void applyPairImpulse(PhysicsEngine other, Vec3 point, Vec3 otherPoint, Vec3 impulse) {
        applyContactImpulse(point, impulse);
        other.applyContactImpulse(otherPoint, impulse.scale(-1));
    }

    private void applyContactImpulse(Vec3 point, Vec3 impulse) {
        if (impulse.lengthSqr() == 0 || !Double.isFinite(impulse.lengthSqr())) {
            return;
        }
        Vector3f velocity = vehicle.getDeltaMovement().toVector3f();
        applyImpact(velocity, impulse, impactArm(point, impulse).multiply(inverseInertia()));
        setVelocity(new Vec3(velocity));
    }

    /** 世界坐标下，作用点沿单位方向的速度和冲量响应 */
    public ImpactAxis impactAxis(Vec3 point, Vec3 direction) {
        return impactAxis(point, direction, vehicle.getDeltaMovement().toVector3f());
    }

    private ImpactAxis impactAxis(Vec3 point, Vec3 direction, Vector3f velocity) {
        Vec3 arm = impactArm(point, direction);
        Vec3 response = arm.multiply(inverseInertia());
        return new ImpactAxis(response, 1.0 / physicsInfo.mass + arm.dot(response), pointSpeed(velocity, direction, arm));
    }

    private double pointSpeed(Vector3f velocity, Vec3 direction, Vec3 arm) {
        return velocity.dot(direction.toVector3f()) + arm.x * suspensionPitchVelocity
                + arm.y * getYawVelocity() + arm.z * suspensionRollVelocity;
    }

    private Vec3 impactArm(Vec3 point, Vec3 direction) {
        VehicleCubeOBB cube = physicsCube();
        Vec3 center = getCenterOfMass();
        // 重心设在底盘下方时，用车体中心的高度计算力臂，避免撞低墙时车头反而上扬
        if (physicsInfo.center.y < -cube.height * 0.5) {
            center = new Vec3(center.x, cube.obb().center().y, center.z);
        }
        // 先算出冲量绕重心的力臂，再按车头朝向分解为俯仰、偏航和侧倾三个分量
        return point.subtract(center).cross(direction).yRot((float) Math.toRadians(vehicle.getYRot()));
    }

    /** 在世界坐标点施加冲量，单位为千克·格/刻 */
    public void applyImpulse(Vec3 point, Vec3 impulse) {
        applyImpulse(point, impulse, 0);
    }

    /** 总冲量在指定刻数内均匀施加，持续时间为零时立即生效 */
    public void applyImpulse(Vec3 point, Vec3 impulse, double duration) {
        if (!(physicsInfo.mass > 0) || !Float.isFinite(physicsInfo.mass) || !Double.isFinite(duration)
                || duration < 0 || impulse.lengthSqr() == 0 || !Double.isFinite(impulse.lengthSqr())) {
            return;
        }
        // 施力时确定绕重心的角冲量，避免载具移动后力臂发生变化
        Vec3 angular = point.subtract(getCenterOfMass()).cross(impulse);
        if (!Double.isFinite(angular.lengthSqr())) {
            return;
        }
        if (duration > 0) {
            impulses.add(new Impulse(impulse, angular, duration));
            return;
        }
        Vector3f velocity = vehicle.getDeltaMovement().toVector3f();
        if (vehicle.hasSuspension()) {
            slideVelocity = slideVelocity.add(impulse.x / physicsInfo.mass, 0, impulse.z / physicsInfo.mass);
        }
        Vec3 localAngular = angular.yRot((float) Math.toRadians(vehicle.getYRot()));
        applyImpact(velocity, impulse, localAngular.multiply(inverseInertia()));
        setVelocity(new Vec3(velocity));
    }

    private void applyImpulses(Vector3f velocity, SuspensionSolver solver) {
        if (impulses.isEmpty()) {
            return;
        }
        float yaw = (float) Math.toRadians(vehicle.getYRot());
        for (int i = impulses.size() - 1; i >= 0; i--) {
            Impulse impulse = impulses.get(i);
            double duration = Math.min(1, impulse.remaining);
            double fraction = duration / impulse.remaining;
            Vec3 linear = impulse.linear.scale(fraction);
            Vec3 angular = impulse.angular.scale(fraction);
            if (solver != null) {
                solver.addImpulse(linear.yRot(yaw), angular.yRot(yaw), duration);
            } else {
                applyImpact(velocity, linear, angular.yRot(yaw).multiply(inverseInertia()));
            }
            if (impulse.remaining <= 1) {
                impulses.remove(i);
            } else {
                impulses.set(i, new Impulse(impulse.linear.subtract(linear), impulse.angular.subtract(angular),
                        impulse.remaining - 1));
            }
        }
        vehicle.hasImpulse = true;
    }

    private void applyImpact(Vector3f velocity, Vec3 direction, Vec3 angularResponse, double impulse) {
        applyImpact(velocity, direction.scale(impulse), angularResponse.scale(impulse));
    }

    private void applyImpact(Vector3f velocity, Vec3 impulse, Vec3 angularChange) {
        Vec3 change = impulse.scale(1.0 / physicsInfo.mass);
        velocity.add(change.toVector3f());
        suspensionPitchVelocity += (float) angularChange.x;
        impactYawVelocity += (float) angularChange.y;
        suspensionRollVelocity += (float) angularChange.z;
        // 横向速度变化越大，轮胎越难立即把行驶方向拉回车头朝向
        double lateral = change.yRot((float) Math.toRadians(vehicle.getYRot())).x;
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
        if (!vehicle.hasSuspension()) {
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

    /** 保留车速中尚未被地面或碰撞抵消的滑移 */
    public Vec3 getSlideVelocity(Vec3 velocity) {
        double speedSqr = slideVelocity.lengthSqr();
        if (speedSqr < SPEED_EPSILON * SPEED_EPSILON) {
            return Vec3.ZERO;
        }
        double ratio = velocity.dot(slideVelocity) / speedSqr;
        return ratio <= 0 ? Vec3.ZERO : slideVelocity.scale(Math.min(1, ratio));
    }

    public float getImpactSlip() {
        return impactSlip;
    }

    public float getYawVelocity() {
        return wheelYawVelocity + impactYawVelocity;
    }

    public void setWheelYawVelocity(float velocity) {
        // 轮胎已积分此前的偏航，本刻只追加新碰撞的转动
        wheelYawVelocity = velocity;
        impactYawVelocity = 0;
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

    public void setVelocity(Vec3 velocity) {
        commitVelocity(velocity);
        vehicle.hasImpulse = true;
    }

    public void commitVelocity(Vec3 velocity) {
        vehicle.setDeltaMovement(velocity);
        driveReference.set((float) velocity.x, (float) velocity.y, (float) velocity.z);
    }

    public boolean setRotation(Quaternionf rotation) {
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

package org.ywzj.vehicle.vehicle.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

import static org.ywzj.vehicle.vehicle.physics.PhysicsEngine.*;

public final class RigidSupport {

    private final PhysicsEngine engine;
    private final AbstractVehicle vehicle;
    private float rotV;
    private int rotTick;
    private Vector3f localRotAxisStart;
    private Vector3f localRotAxisStartO;
    private Vector3f localRotAxisEnd;
    private Vector3f localRotAxisEndO;
    private Vector3f localRotAxisVec;
    private Vector3f planeSupport;
    private Vector3f planeU;
    private Vector3f planeV;

    public RigidSupport(PhysicsEngine engine) {
        this.engine = engine;
        this.vehicle = engine.vehicle;
    }

    public Vec3 supportVelocity(VehicleCubeOBB.CubePoint point, Vec3 velocity, Vec3 up) {
        VehicleCubeOBB cube = engine.physicsCube();
        var context = point.cubePointContext;
        Vector3f pos = point.cachedWorldPos();
        context.supportY += 0.1f + (float) (cube.offset().y - cube.height / 2);
        BlockPos block = BlockPos.containing(pos.x, context.supportY, pos.z);
        if (!vehicle.level().getBlockState(block).isSolid()
                || (isHalfBlock(context.blockState()) && context.supportY >= block.getY() + 0.55)) {
            return velocity;
        }
        double tilt = Math.acos(Mth.clamp(up.y, -1, 1));
        double peak = Math.toRadians(15);
        double limit = Math.toRadians(30);
        double ratio = tilt <= peak ? tilt / peak : Math.max(0, (limit - tilt) / (limit - peak));
        return velocity.add(up.scale(Mth.lerp(ratio, 0, 0.01)));
    }

    public void solve(List<VehicleCubeOBB.CubePoint> touchPoints, Vector3f[] axes, Vector3f velocity,
                      Vector3f acceleration, Vector3f force) {
        VehicleCubeOBB physicsCube = engine.physicsCube();
        float mass = engine.physicsInfo.mass;
        Vector3f gravityCenter = engine.physicsInfo.center.toVector3f()
                .add(acceleration.mul((float) (physicsCube.height * 8)));
        if (force.y >= G * mass) {
            velocity.y -= G;
            vehicle.setOnGround(false);
            return;
        }
        if (touchPoints.isEmpty()) {
            centerRot(gravityCenter, axes);
            damp(engine.angularDampingAir);
            velocity.y -= G;
            vehicle.setOnGround(false);
            return;
        }
        vehicle.setOnGround(true);
        List<Vector3f> localForcePoints = new ArrayList<>();
        for (var point : touchPoints) {
            if (CollisionQuery.bodySupportAlignment(point, axes) <= 0) {
                continue;
            }
            var context = point.cubePointContext;
            if (isHalfBlock(context.blockState()) && context.supportY > context.blockPos().y + 0.6f) {
                continue;
            }
            localForcePoints.add(point.obbLocalPos());
        }
        if (localForcePoints.isEmpty()) {
            damp(engine.angularDampingAir);
            centerRot(gravityCenter, axes);
            velocity.y -= G;
            return;
        }
        Vector3f gLocalDirection = gravity(axes);
        setPlane(gLocalDirection);
        Vector2f gc = project(gravityCenter);
        if (localForcePoints.size() > 2) {
            HashMap<Vector2f, Vector3f> points = new HashMap<>();
            for (Vector3f forcePoint : localForcePoints) {
                points.put(project(forcePoint), forcePoint);
            }
            localRotAxisStartO = localRotAxisStart;
            localRotAxisEndO = localRotAxisEnd;
            List<Vector2f> polygon = VectorUtil.convexHull(new ArrayList<>(points.keySet()));
            // 重心落在支撑范围内时停止倾倒
            if (VectorUtil.isPointInPolygon(gc, polygon)) {
                velocity.y = Math.max(0, velocity.y);
                rotV = 0;
                engine.climb(touchPoints);
                settle(physicsCube, localForcePoints);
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
        } else {
            // 从接触点到重心的向量，投影到支撑平面上
            Vector3f v = new Vector3f(gravityCenter).sub(localForcePoints.get(0));
            Vector3f vProj = new Vector3f(v).sub(new Vector3f(gLocalDirection).mul(v.dot(gLocalDirection)));
            float len = vProj.length();
            if (len < 0.0001f) {
                rotV = 0;
                return;
            }
            Vector3f axisDir = new Vector3f(gLocalDirection).cross(vProj).normalize();
            float axisHalfLen = 0.5f;
            localRotAxisStart = new Vector3f(axisDir).mul(axisHalfLen).add(localForcePoints.get(0));
            localRotAxisEnd = new Vector3f(axisDir).mul(-axisHalfLen).add(localForcePoints.get(0));
        }
        checkDirection(gravityCenter);
        rotLoss(gc);
        localRotAxisVec = new Vector3f(localRotAxisEnd).sub(localRotAxisStart);
        Vector3f netForceLocal = new Vector3f(gLocalDirection).mul(G * mass);
        netForceLocal.add(force.dot(axes[0]), force.dot(axes[1]), force.dot(axes[2]));
        Vector3f axis = new Vector3f(localRotAxisVec).normalize();
        Vector3f arm = new Vector3f(gravityCenter).sub(localRotAxisStart);
        float torque = Math.abs(new Vector3f(arm).cross(netForceLocal).dot(axis));
        float moi = momentOfInertia(axis, arm, physicsCube, mass);
        float angularAccel = moi > 0.001f ? engine.torqueScale * torque / moi : 0;
        rotV = Math.min(rotV * engine.angularDampingGround + angularAccel, engine.maxRotV);
        rot(axes);
    }

    private void settle(VehicleCubeOBB physicsCube, List<Vector3f> localForcePoints) {
        if (localForcePoints.stream().anyMatch(point -> point.y >= -physicsCube.obb().extents().y - 0.01)) {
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
    }

    public void stop() {
        rotV = 0;
    }

    public void damp(float retention) {
        rotV *= retention;
        if (rotV < 0.001f) {
            rotV = 0;
        }
    }

    public void recoil(Vec3 pivot, Vec3 fireDirection, float recoil) {
        OBB obb = vehicle.getMainCubeOBB().obb();
        Vector3f[] axes = obb.getAxes();
        Vector3f forceStartLocal = obb.worldToLocal(pivot.add(fireDirection.scale(5)).toVector3f(), axes);
        Vector3f forcePointLocal = obb.worldToLocal(pivot.toVector3f(), axes);
        // 从射击方向的前方指回炮口，得到车体坐标系下的后坐力方向
        Vector3f force = new Vector3f(forcePointLocal).sub(forceStartLocal);
        setPlane(force);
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

    static float momentOfInertia(Vector3f axis, Vector3f r, VehicleCubeOBB cube, float mass) {
        float w = (float) cube.getWidth();
        float h = (float) cube.getHeight();
        float d = (float) cube.getDepth();
        float Ix = mass / 12f * (h * h + d * d);
        float Iy = mass / 12f * (w * w + d * d);
        float Iz = mass / 12f * (w * w + h * h);
        float I_center = Ix * axis.x * axis.x + Iy * axis.y * axis.y + Iz * axis.z * axis.z;
        Vector3f projOnAxis = new Vector3f(axis).mul(r.dot(axis));
        Vector3f perp = new Vector3f(r).sub(projOnAxis);
        float distSq = perp.lengthSquared();
        return I_center + mass * distSq;
    }

    private static Vector3f gravity(Vector3f[] axes) {
        Vector3f g = new Vector3f(0, -1, 0);
        return new Vector3f(g.dot(axes[0]), g.dot(axes[1]), g.dot(axes[2]));
    }

    private void centerRot(Vector3f center, Vector3f[] axes) {
        if (localRotAxisVec == null) {
            return;
        }
        localRotAxisStart = new Vector3f(center).sub(localRotAxisVec);
        localRotAxisEnd = new Vector3f(center).add(localRotAxisVec);
        setPlane(gravity(axes));
        checkDirection(center);
        rot(axes);
    }

    private Vector2f perpendicular(Vector2f center, Vector3f start, Vector3f end) {
        Vector2f a = project(start);
        Vector2f ab = project(end).sub(a);
        float t = new Vector2f(center).sub(a).dot(ab) / ab.dot(ab);
        return new Vector2f(center).sub(a.add(ab.mul(t)));
    }

    private void rotLoss(Vector2f rotToPoint) {
        if (localRotAxisStartO == null || localRotAxisEndO == null) {
            return;
        }
        Vector2f perp1 = perpendicular(rotToPoint, localRotAxisStart, localRotAxisEnd);
        Vector2f perp2 = perpendicular(rotToPoint, localRotAxisStartO, localRotAxisEndO);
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
        OBB obb = engine.physicsCube().obb();
        Vector3f start = obb.localToWorld(localRotAxisStart, axes);
        Vector3f axis = obb.localToWorld(localRotAxisEnd, axes).sub(start).normalize();
        Quaternionf step = new Quaternionf().fromAxisAngleRad(axis, rotV);
        Vector3f position = step.transform(vehicle.position().toVector3f().sub(start)).add(start);
        if (engine.setRotation(step.mul(vehicle.rotYXZ()))) {
            rotTick = 10;
            vehicle.setPos(new Vec3(position));
        }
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

    private void setPlane(Vector3f normal) {
        planeSupport = new Vector3f(normal).normalize();
        planeU = new Vector3f(1, 0, 0).cross(planeSupport).normalize();
        planeV = new Vector3f(planeSupport).cross(planeU).normalize();
    }

    private Vector2f project(Vector3f point) {
        Vector3f projected = new Vector3f(point).sub(new Vector3f(planeSupport).mul(point.dot(planeSupport)));
        return new Vector2f(projected.dot(planeU), projected.dot(planeV));
    }

}

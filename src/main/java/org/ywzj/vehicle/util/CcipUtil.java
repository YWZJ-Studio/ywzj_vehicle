package org.ywzj.vehicle.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;

public class CcipUtil {

    private static final int MAX_TICKS = 1200;

    public static int predictionTicks(int life) {
        return Math.min(MAX_TICKS - 1, life) + 1;
    }

    public static Vec3 computeCcipSameHeight(Vec3 startPos, Vec3 startVelocity, float friction) {
        Vec3 position = Vec3.ZERO;
        Vec3 velocity = startVelocity;
        double gravity = PhysicsEngine.G;
        int maxTicks = (int) Math.ceil(2 * Math.max(startVelocity.y, 0) / gravity) + 2;
        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3 nextPosition = position.add(velocity);
            if (velocity.y < 0 && nextPosition.y <= 0) {
                double fraction = position.y / -velocity.y;
                Vec3 impact = position.add(velocity.scale(fraction));
                return startPos.add(impact.x, 0, impact.z);
            }
            position = nextPosition;
            velocity = velocity.scale(1 - friction).add(0, -gravity, 0);
        }
        return null;
    }

    public static Vec3 computeCcip(Level level, Vec3 startPos, Vec3 startVelocity, float friction) {
        double x = startPos.x;
        double y = startPos.y;
        double z = startPos.z;
        double vx = startVelocity.x;
        double vy = startVelocity.y;
        double vz = startVelocity.z;
        double g = PhysicsEngine.G;
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (speed > 0) {
                double dragFactor = friction * speed;
                vx -= dragFactor * vx;
                vy -= dragFactor * vy;
                vz -= dragFactor * vz;
            }
            vy -= g;
            x += vx;
            y += vy;
            z += vz;
            int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
            if (y <= groundY) {
                return new Vec3(x, groundY, z);
            }
        }
        return null;
    }

    public static Vec3 computeCcipRocket(Level level, Entity entity, Vec3 startPos, Vec3 startVelocity,
                                         Vec3 thrustDirection, float thrust, float mass, float motorBurnTime,
                                         float friction, int life) {
        Vec3 position = startPos;
        Vec3 velocity = startVelocity;
        Vec3 lookDirection = thrustDirection.normalize();
        int maxTicks = predictionTicks(life);
        for (int tickCount = 1; tickCount <= maxTicks; tickCount++) {
            if (tickCount <= motorBurnTime) {
                velocity = velocity.add(lookDirection.scale(PhysicsHelper.accelerationPerTick(thrust, mass)));
            }
            double speedSqr = velocity.lengthSqr();
            if (speedSqr > 0) {
                Vec3 drag = velocity.normalize().scale(-PhysicsHelper.dragAccelerationPerTick(friction, mass, speedSqr));
                velocity = velocity.add(drag);
            }
            velocity = velocity.subtract(0, PhysicsEngine.G, 0);

            Vec3 nextPosition = position.add(velocity);
            Vec3 hitCheckEnd = nextPosition.add(velocity);
            HitResult result = level.clip(new ClipContext(nextPosition, hitCheckEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (result.getType() != HitResult.Type.MISS) {
                return result.getLocation();
            }
            position = nextPosition;
        }
        return null;
    }

    public static Vec3 computeCcipCannon(Level level, Entity entity, Vec3 startPos, Vec3 startVelocity, float friction, int life) {
        Vec3 position = startPos;
        Vec3 velocity = startVelocity;
        double g = PhysicsEngine.G;
        int maxTicks = predictionTicks(life);
        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3 nextPosition = position.add(velocity);
            HitResult result = level.clip(new ClipContext(position, nextPosition, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (result.getType() != HitResult.Type.MISS) {
                return result.getLocation();
            }
            position = nextPosition;
            velocity = velocity.scale(1 - friction).add(0, -g, 0);
        }
        return null;
    }

}

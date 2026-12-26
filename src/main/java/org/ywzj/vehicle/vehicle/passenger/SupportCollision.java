package org.ywzj.vehicle.vehicle.passenger;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.structure.OBB;

import java.util.List;

public final class SupportCollision {

    private static final double SKIN = 0.06;
    private static final double FLOOR_RECOVERY = 0.5;
    private static final double SLIDE_SLOPE = Math.sin(Math.toRadians(15));
    // 落点每刻的速度变化（格/刻²），平稳行驶时静摩擦足以保持吸附
    private static final double SLIP_ACCELERATION = 0.12;
    private static final double EJECT_ACCELERATION = 0.6;
    private final Entity entity;
    private final AbstractVehicle vehicle;
    // 限于本次移动。旁观端只在跨步试算时才需要车体碰撞盒。
    private List<OBB> obbs;

    SupportCollision(Entity entity, AbstractVehicle vehicle) {
        this.entity = entity;
        this.vehicle = vehicle;
    }

    public static void push(Entity entity, AbstractVehicle vehicle) {
        SupportCollision collision = new SupportCollision(entity, vehicle);
        Vec3 push = vehicle.collideEntity(entity, entity.getBoundingBox(), collision.obbs());
        collision.move(push, false);
    }

    boolean follow(Vec3 movement, boolean recover, boolean interpolating) {
        if (interpolating) {
            move(movement, true);
            return true;
        }
        if (entity.getDeltaMovement().y > 0) {
            return false;
        }
        AABB box = entity.getBoundingBox().move(movement);
        Floor floor = findFloor(obbs(), box, recover);
        if (floor == null) {
            return false;
        }
        Vec3 correction = floorCorrection(floor);
        Vec3 velocity = entity.getDeltaMovement();
        entity.setDeltaMovement(velocity.x, 0, velocity.z);
        Vec3 push = vehicle.collideEntity(entity, box.move(correction), obbs());
        move(movement.add(correction).add(push), recover);
        return true;
    }

    private List<OBB> obbs() {
        if (obbs == null) {
            obbs = vehicle.getOBBs();
        }
        return obbs;
    }

    private record Floor(double lift, Vec3 normal) {}

    public static boolean isFloor(Vec3 mtv) {
        return mtv.y > 0 && mtv.y * mtv.y >= mtv.horizontalDistanceSqr();
    }

    @Nullable
    private static Floor findFloor(List<OBB> obbs, AABB box, boolean recover) {
        Floor floor = probeFloor(obbs, box, SKIN);
        // 已站稳的实体被方块顶起时，才允许从半格高处找回车板
        return floor == null && recover ? probeFloor(obbs, box, FLOOR_RECOVERY) : floor;
    }

    @Nullable
    private static Floor probeFloor(List<OBB> obbs, AABB box, double depth) {
        // 额外下探以覆盖恰好相切的车板，修正量仍限制在探测深度内
        double reach = depth + 1.0E-4;
        AABB probe = box.expandTowards(0, -reach, 0);
        double lift = Double.NEGATIVE_INFINITY;
        Vec3 normal = null;
        for (OBB obb : obbs) {
            if (!OBB.isColliding(obb, probe)) {
                continue;
            }
            Vec3 mtv = new Vec3(obb.calculateMTV(probe));
            if (!isFloor(mtv)) {
                continue;
            }
            double height = Math.max(-depth, mtv.lengthSqr() / mtv.y - reach);
            if (height > lift) {
                lift = height;
                normal = mtv;
            }
        }
        return normal == null ? null : new Floor(lift, normal.normalize());
    }

    private Vec3 floorCorrection(Floor floor) {
        Vec3 correction = new Vec3(0, floor.lift, 0);
        // 超过 15° 后沿重力在支撑面上的投影缓慢下滑，玩家由本机计算
        double slope = floor.normal.horizontalDistance();
        if (slope > SLIDE_SLOPE && !(entity instanceof ServerPlayer)) {
            Vec3 downhill = floor.normal.scale(floor.normal.y).subtract(0, 1, 0);
            correction = correction.add(downhill.scale(0.08 * (1 - SLIDE_SLOPE / slope)));
        }
        return correction;
    }

    public static Vec3 ceilingPush(Entity entity, AbstractVehicle vehicle, AABB box, List<OBB> obbs, Vec3 mtv) {
        // 车内撞顶只竖直下压，最多压回车板
        double down = mtv.lengthSqr() / mtv.y;
        Floor floor = probeFloor(obbs, box, Math.max(FLOOR_RECOVERY, entity.maxUpStep()) - down);
        if (floor != null) {
            return new Vec3(0, Mth.clamp(floor.lift, down, 0), 0);
        }
        // 只有被车底和地形夹住时才向外推
        double drop = Shapes.collide(Direction.Axis.Y, box, entity.level().getBlockCollisions(entity,
                box.expandTowards(0, mtv.y, 0)), mtv.y);
        if (drop > mtv.y + 1.0E-7) {
            Vec3 direction = entity.position().subtract(vehicle.position()).normalize().scale(0.2);
            return new Vec3(direction.x, 0, direction.z);
        }
        return mtv;
    }

    @Nullable
    static Vec3 playerLanding(ServerPlayer player, List<OBB> obbs, Vec3 position, boolean recover) {
        AABB box = player.getBoundingBox().move(position.subtract(player.position()));
        Floor floor = findFloor(obbs, box, recover);
        if (floor == null || floor.lift > SKIN) {
            return null;
        }
        if (!recover) {
            return position;
        }
        // 车板上方可能露出方块。脚下没有方块且仍在贴地范围时，保留客户端高度。
        double lift = floor.lift;
        double y = box.minY + lift;
        AABB feet = new AABB(box.minX, y, box.minZ, box.maxX, y + FLOOR_RECOVERY, box.maxZ);
        double drop = Shapes.collide(Direction.Axis.Y, box.move(0, lift + FLOOR_RECOVERY, 0),
                player.level().getBlockCollisions(player, feet), -FLOOR_RECOVERY);
        return drop == -FLOOR_RECOVERY && lift >= -SKIN ? position : position.add(0, lift + FLOOR_RECOVERY + drop, 0);
    }

    private void move(Vec3 movement, boolean canStep) {
        if (movement.lengthSqr() == 0) {
            return;
        }
        Vec3 allowed = collideBlocks(entity.getBoundingBox(), movement);
        if (canStep && allowed.horizontalDistanceSqr() < movement.horizontalDistanceSqr()) {
            allowed = tryStep(movement, allowed);
        }
        entity.setPos(entity.position().add(allowed));
    }

    private Vec3 collideBlocks(AABB box, Vec3 movement) {
        return entity.noPhysics ? movement : Entity.collideBoundingBox(entity, movement, box, entity.level(), List.of());
    }

    private Vec3 tryStep(Vec3 movement, Vec3 allowed) {
        double height = Math.min(entity.getStepHeight(), FLOOR_RECOVERY);
        if (height <= 0) {
            return allowed;
        }
        AABB box = entity.getBoundingBox();
        Vec3 step = collideBlocks(box, movement.add(0, height, 0));
        if (step.horizontalDistanceSqr() <= allowed.horizontalDistanceSqr()) {
            return allowed;
        }
        // 跨过后落回车板或方块上，再按落点处理车内碰撞
        Vec3 down = new Vec3(0, movement.y - step.y, 0);
        step = step.add(collideBlocks(box.move(step), down));
        AABB landing = box.move(step);
        Vec3 velocity = entity.getDeltaMovement();
        Vec3 push = vehicle.collideEntity(entity, landing, obbs());
        if (push.lengthSqr() == 0) {
            return step;
        }
        if (push.y >= -SKIN) {
            step = step.add(collideBlocks(landing, push));
            if (step.horizontalDistanceSqr() > allowed.horizontalDistanceSqr()) {
                return step;
            }
        }
        // 跨不过去时，撤销试算对速度的影响
        entity.setDeltaMovement(velocity);
        return allowed;
    }

    boolean applyInertia(@Nullable Vec3 previous, Vec3 velocity) {
        if (previous == null) {
            return false;
        }
        Vec3 inertia = previous.subtract(velocity);
        double acceleration = inertia.length();
        if (acceleration >= EJECT_ACCELERATION) {
            // 脱离时恢复世界速度，保留冲击前的大部分动量，稍微抬起避免立即重新吸附
            Vec3 launch = previous.lerp(velocity, 0.2);
            double lift = Math.min(0.4, acceleration * 0.3);
            entity.addDeltaMovement(new Vec3(launch.x, Math.max(previous.y, velocity.y) + lift, launch.z));
            clipInertia(velocity);
            return true;
        }
        double horizontal = inertia.horizontalDistance();
        boolean slipping = horizontal > SLIP_ACCELERATION;
        if (slipping) {
            // 超过静摩擦的部分交给原版移动，保留碰撞和摩擦衰减
            entity.addDeltaMovement(inertia.multiply(1, 0, 1).scale(1 - SLIP_ACCELERATION / horizontal));
        }
        // 连续滑移累积的速度在加速度恢复正常后仍可能穿墙
        if (slipping || entity.getDeltaMovement().horizontalDistance() > entity.getBbWidth() * 0.5) {
            clipInertia(Vec3.ZERO);
        }
        return false;
    }

    // 滑移时传入零速度，甩离后先扣除载具速度，在车体系内限制相对位移
    void clipInertia(Vec3 carrierVelocity) {
        Vec3 movement = entity.getDeltaMovement().subtract(carrierVelocity);
        if (movement.horizontalDistanceSqr() == 0) {
            return;
        }
        // 按实体宽度分步，避免中心越过薄壁后被反向推出
        int steps = Mth.clamp(Mth.ceil(movement.length() / (entity.getBbWidth() * 0.4)), 1, 64);
        Vec3 step = movement.scale(1.0 / steps);
        Vec3 allowed = Vec3.ZERO;
        AABB box = entity.getBoundingBox();
        List<OBB> boxes = obbs();
        for (int i = 0; i < steps; i++) {
            allowed = allowed.add(step);
            AABB next = box.move(allowed);
            for (OBB obb : boxes) {
                if (!OBB.isColliding(obb, next)) {
                    continue;
                }
                Vec3 mtv = new Vec3(obb.calculateMTV(next));
                double horizontal = mtv.horizontalDistanceSqr();
                if (horizontal <= mtv.y * mtv.y) {
                    continue;
                }
                // 本步停在墙面，剩余位移沿墙滑动
                Vec3 side = mtv.multiply(1, 0, 1);
                double into = -step.dot(side);
                if (into > 0) {
                    allowed = allowed.add(side.scale(Math.min(into, mtv.lengthSqr()) / horizontal));
                    step = step.add(side.scale(into / horizontal));
                    next = box.move(allowed);
                }
            }
        }
        entity.setDeltaMovement(carrierVelocity.add(allowed));
    }

}

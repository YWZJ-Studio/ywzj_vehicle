package org.ywzj.vehicle.vehicle.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import org.joml.Math;
import org.joml.Vector3f;
import org.ywzj.vehicle.api.event.VehicleCollectCollisionEvent;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.part.SuspensionUnit;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.*;

import static org.ywzj.vehicle.vehicle.physics.PhysicsEngine.*;

public final class CollisionQuery {

    private final AbstractVehicle vehicle;
    public static final double BODY_CONTACT_SKIN = 0.02;
    private static final double BODY_CONTACT_RECOVERY = 0.25;
    private final Set<VehicleCubeOBB.CubePoint> vehicleContactPoints = new HashSet<>();
    private double climbStartHeight = Double.NaN;
    public boolean climbBlocked;

    public CollisionQuery(AbstractVehicle vehicle) {
        this.vehicle = vehicle;
    }

    /**
     * 根据车头、车尾和底盘碰到的地形尝试抬升车身，抬升后需要重新采样
     */
    public boolean climb(List<VehicleCubeOBB.CubePoint> touchPoints, boolean suspensionGrounded) {
        touchPoints = touchPoints.stream().filter(point -> !vehicleContactPoints.contains(point)).toList();
        VehicleCubeOBB physicsCube = vehicle.getMainCubeOBB();
        Vec3 bottomPosition = vehicle.relativeRotPos(physicsCube.offset()
                .add(new Vec3(0, physicsCube.bottomPoint.obbLocalPos().y + 0.01f, 0))
                .add(vehicle.position()), true);
        boolean hasSuspension = vehicle.hasSuspension();
        if (hasSuspension && !canSuspensionClimb(touchPoints, bottomPosition.y, suspensionGrounded)) {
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
            DoubleSummaryStatistics surfaces = climbPoints.stream().mapToDouble(CollisionQuery::contactSurfaceHeight).summaryStatistics();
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

    public BodyContacts collectContacts(Vector3f[] axes, boolean withBodySupports) {
        vehicleContactPoints.clear();
        List<VehicleCubeOBB.CubePoint> touchPoints = new ArrayList<>();
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (VehicleCubeOBB.CubePoint point : vehicle.getMainCubeOBB().cubePoints()) {
            Vector3f position = point.worldPos(axes);
            BlockPos blockPos = BlockPos.containing(position.x, position.y, position.z);
            BlockState state = states.computeIfAbsent(blockPos, vehicle.level()::getBlockState);
            if (state.isSolid() && position.y < blockPos.getY() + blockHeight(state)) {
                point.cubePointContext.setBlockPos(Vec3.atBottomCenterOf(blockPos));
                point.cubePointContext.setBlockState(state);
                touchPoints.add(point);
            }
        }
        // 地形支撑
        Map<VehicleCubeOBB.CubePoint, Double> supports = withBodySupports
                ? collectBodySupports(axes, states) : new LinkedHashMap<>();
        Set<VehicleCubeOBB.CubePoint> collected = new HashSet<>(touchPoints);
        // 载具支撑
        Map<VehicleCubeOBB.CubePoint, VehicleHit> vehicles = new LinkedHashMap<>();
        List<VehicleBox> vehicleBoxes = getVehicleCollisionBoxes(OBB.toAABB(List.of(vehicle.getMainCubeOBB().obb()))
                .inflate(BODY_CONTACT_RECOVERY));
        if (!vehicleBoxes.isEmpty()) {
            for (VehicleCubeOBB.CubePoint point : vehicle.getMainCubeOBB().cubePoints()) {
                if (collected.contains(point) || supports.containsKey(point)) {
                    continue;
                }
                Vec3 position = new Vec3(point.cachedWorldPos());
                Optional<VehicleHit> support = bodySupportAlignment(point, axes) > 0
                        ? findVehicleSupport(vehicleBoxes, position.add(0, BODY_CONTACT_RECOVERY, 0),
                                position.add(0, -BODY_CONTACT_SKIN, 0), null) : Optional.empty();
                if (support.isEmpty() && vehicleBoxes.stream().noneMatch(candidate -> candidate.box().contains(position))) {
                    continue;
                }
                point.cubePointContext.setBlockPos(support.map(VehicleHit::position).orElse(position).add(0, -1, 0));
                point.cubePointContext.setBlockState(null);
                touchPoints.add(point);
                collected.add(point);
                vehicleContactPoints.add(point);
                if (support.isPresent()) {
                    vehicles.put(point, support.get());
                    if (withBodySupports) {
                        supports.put(point, support.get().position().y);
                    }
                }
            }
        }
        for (VehicleCubeOBB.CubePoint point : supports.keySet()) {
            if (collected.add(point)) {
                touchPoints.add(point);
            }
        }
        // 兼容支撑
        MinecraftForge.EVENT_BUS.post(new VehicleCollectCollisionEvent(vehicle, touchPoints));
        if (!supports.isEmpty() || !vehicles.isEmpty()) {
            Set<VehicleCubeOBB.CubePoint> remaining = new HashSet<>(touchPoints);
            supports.keySet().retainAll(remaining);
            vehicles.keySet().retainAll(remaining);
        }
        if (withBodySupports) {
            for (VehicleCubeOBB.CubePoint point : touchPoints) {
                if (!collected.contains(point) && bodySupportAlignment(point, axes) > 0) {
                    supports.putIfAbsent(point, (double) point.cachedWorldPos().y);
                }
            }
        }

        return new BodyContacts(touchPoints, supports, vehicles);
    }

    public boolean containsCenter() {
        Vec3 center = new Vec3(vehicle.getMainCubeOBB().obb().center());
        BlockPos pos = BlockPos.containing(center);
        BlockState state = vehicle.level().getBlockState(pos);
        return state.isSolid() && state.getCollisionShape(vehicle.level(), pos).toAabbs().stream()
                .anyMatch(box -> box.move(pos).contains(center));
    }

    private Map<VehicleCubeOBB.CubePoint, Double> collectBodySupports(
            Vector3f[] axes, Map<BlockPos, BlockState> states) {
        Map<VehicleCubeOBB.CubePoint, Double> supports = new LinkedHashMap<>();
        for (VehicleCubeOBB.CubePoint point : vehicle.getMainCubeOBB().cubePoints()) {
            if (bodySupportAlignment(point, axes) <= 0) {
                continue;
            }
            Vector3f position = point.cachedWorldPos();
            BlockPos blockPos = BlockPos.containing(position.x, position.y - BODY_CONTACT_SKIN, position.z);
            BlockState state = states.computeIfAbsent(blockPos, vehicle.level()::getBlockState);
            if (!state.isSolid()) {
                continue;
            }
            double supportHeight = blockPos.getY() + blockHeight(state);
            double gap = position.y - supportHeight;
            if (gap <= BODY_CONTACT_SKIN
                    && (gap >= -BODY_CONTACT_RECOVERY || point.cubeFace() == VehicleCubeOBB.CubeFace.BOTTOM)
                    && isOpenSupportSurface(new Vec3(position.x, supportHeight, position.z))) {
                supports.put(point, supportHeight);
                point.cubePointContext.setBlockPos(Vec3.atBottomCenterOf(blockPos));
                point.cubePointContext.setBlockState(state);
            }
        }
        return supports;
    }

    public Map<Vec3, List<WallContact>> collectWallContacts(List<VehicleCubeOBB.CubePoint> touchPoints, Vector3f[] axes) {
        Map<Vec3, List<WallContact>> walls = new LinkedHashMap<>();
        VehicleCubeOBB cube = vehicle.getMainCubeOBB();
        for (VehicleCubeOBB.CubePoint point : touchPoints) {
            if (vehicleContactPoints.contains(point)) {
                continue;
            }
            VehicleCubeOBB.CubeFace face = point.cubeFace();
            boolean supportPoint = face == VehicleCubeOBB.CubeFace.BOTTOM || face == VehicleCubeOBB.CubeFace.TOP
                    || (!climbBlocked && point.obbLocalPos().y < -cube.height * 0.5 + cube.spaceY);
            Vec3 position = new Vec3(point.cachedWorldPos());
            Vec3 normal = Vec3.ZERO;
            double depth = 0;
            // 从上个位置沿本次位移找出撞到的方块面，斜撞时才能保留沿墙滑动的速度
            if (point.cubePointContext.blockState() != null) {
                BlockPos pos = BlockPos.containing(point.cubePointContext.blockPos());
                AABB box = new AABB(0, 0, 0, 1, blockHeight(point.cubePointContext.blockState()), 1);
                BlockHitResult hit = AABB.clip(List.of(box), position.subtract(vehicle.deltaMovementO), position, pos);
                if (hit != null) {
                    // 撞地保留方块顶面的法线，接地时底部采样点仍用于越障
                    Direction direction = hit.getDirection();
                    if (direction == Direction.DOWN || (supportPoint && vehicle.onGround() && direction != Direction.UP)) {
                        continue;
                    }
                    BlockState adjacent = vehicle.level().getBlockState(pos.relative(direction));
                    if (adjacent.isSolid() && (!isHalfBlock(adjacent) || hit.getLocation().y < pos.getY() + 0.5)) {
                        continue;
                    }
                    normal = Vec3.atLowerCornerOf(direction.getNormal());
                    depth = hit.getLocation().subtract(position).dot(normal);
                }
            }
            if (normal == Vec3.ZERO) {
                // 支撑点没有命中方块面时，不推算墙面法线
                if (supportPoint) {
                    continue;
                }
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
    public static double bodySupportAlignment(VehicleCubeOBB.CubePoint point, Vector3f[] axes) {
        return switch (point.cubeFace()) {
            case LEFT -> -axes[0].y;
            case RIGHT -> axes[0].y;
            case FRONT -> -axes[2].y;
            case BACK -> axes[2].y;
            case TOP -> -axes[1].y;
            case BOTTOM -> axes[1].y;
        };
    }

    private boolean canSuspensionClimb(List<VehicleCubeOBB.CubePoint> touchPoints, double bottomHeight, boolean suspensionGrounded) {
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
        double clearance = Math.max(BODY_CONTACT_SKIN, vehicle.getMainCubeOBB().height);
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

    private static double blockHeight(BlockState state) {
        return isHalfBlock(state) ? 0.5 : 1;
    }

    private static double contactSurfaceHeight(VehicleCubeOBB.CubePoint point) {
        return point.cubePointContext.blockPos().y + blockHeight(point.cubePointContext.blockState());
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

    /**
     * 持续顶住障碍时，在受撞面附近寻找可以撞碎的方块
     */
    public void destroyWall(VehicleCubeOBB.CubeFace face, Vec3 normal) {
        VehicleCubeOBB physicsCube = vehicle.getMainCubeOBB();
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
            BlockState state = vehicle.level().getBlockState(pos);
            if (!state.isSolid()) {
                continue;
            }
            AABB box = new AABB(pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + blockHeight(state), pos.getZ() + 1);
            if (box.intersects(bounds)) {
                boxes.add(box);
            }
        }
        return boxes;
    }

    public List<VehicleBox> getSuspensionBoxes(AABB bounds) {
        return getVehicleCollisionBoxes(bounds.inflate(BODY_CONTACT_SKIN));
    }

    private List<VehicleBox> getVehicleCollisionBoxes(AABB bounds) {
        if (!vehicle.collision || vehicle.noPhysics) {
            return List.of();
        }
        List<VehicleBox> boxes = new ArrayList<>();
        VehicleBox carrier = VehicleSupport.carrierBox(vehicle);
        if (carrier != null) {
            boxes.add(carrier);
        }
        // 同一支撑接触只在被支撑体一侧求解，避免反向重复施加位置修正。
        for (AbstractVehicle other : vehicle.level().getEntitiesOfClass(AbstractVehicle.class, bounds,
                other -> other != vehicle && other.collision && !other.noPhysics
                        && (carrier == null || other != carrier.vehicle())
                        && !VehicleSupport.isSupportedBy(other, vehicle)
                        && !vehicle.isPassengerOfSameVehicle(other))) {
            other.getMainCubeOBB().refresh(other);
            boxes.add(new VehicleBox(other, other.getMainCubeOBB().obb()));
        }
        return boxes;
    }

    public Optional<VehicleHit> findVehicleSupportHit(Vec3 start, Vec3 end) {
        return findVehicleSupport(getSuspensionBoxes(new AABB(start, end)), start, end, null);
    }

    public Optional<VehicleHit> findVehicleSupportHit(List<VehicleBox> boxes, Vec3 start, Vec3 end) {
        if (boxes.isEmpty()) {
            return Optional.empty();
        }
        return findVehicleSupport(boxes, start, end, new AABB(start, end).inflate(BODY_CONTACT_SKIN));
    }

    private Optional<VehicleHit> findVehicleSupport(List<VehicleBox> boxes, Vec3 start, Vec3 end, AABB probe) {
        VehicleHit nearest = null;
        VehicleBox carrier = probe == null ? null : VehicleSupport.carrierBox(vehicle);
        for (VehicleBox candidate : boxes) {
            if (probe != null && candidate != carrier && !candidate.vehicle().getBoundingBox().intersects(probe)) {
                continue;
            }
            OBB box = candidate.box();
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
            if (nearest == null || start.distanceToSqr(position) < start.distanceToSqr(nearest.position())) {
                nearest = new VehicleHit(candidate.vehicle(), position, normal);
            }
        }
        return Optional.ofNullable(nearest);
    }

}

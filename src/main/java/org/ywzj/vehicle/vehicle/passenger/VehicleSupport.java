package org.ywzj.vehicle.vehicle.passenger;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.Channel;
import org.ywzj.vehicle.network.message.ClientVehicleSupport;
import org.ywzj.vehicle.network.message.ServerVehicleSupport;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.structure.OBB;

import java.util.IdentityHashMap;
import java.util.Map;

@Mod.EventBusSubscriber
public class VehicleSupport {

    private static final Map<Entity, VehicleSupport> CLIENT = new IdentityHashMap<>();
    private static final Map<Entity, VehicleSupport> SERVER = new IdentityHashMap<>();
    private static final Map<AbstractVehicle, VehicleSupport> VEHICLES = new IdentityHashMap<>();
    private static final Map<AbstractVehicle, VehicleSupport> CLIENT_VEHICLES = new IdentityHashMap<>();
    private static final double SKIN = 0.06;
    private static final int INTERVAL = 3;
    // 落点每刻的速度变化（格/刻²），平稳行驶时静摩擦足以保持吸附。
    private static final double SLIP_ACCELERATION = 0.12;
    private static final double EJECT_ACCELERATION = 0.6;
    // 限制单次自主位移，载具本身的速度不计入。
    private static final double MAX_MOVE_SQR = 4 * 4;

    private final AbstractVehicle vehicle;
    private Vec3 local;
    private Vec3 world;
    private Vec3 supportVelocity;
    private Quaternionf rotation;
    private float yaw;
    private int ticks;
    private ServerVehicleSupport target;
    private PhysicsEngine.VehicleBox carrierBox;

    private VehicleSupport(AbstractVehicle vehicle, Vec3 position, float partialTick) {
        this.vehicle = vehicle;
        rotation = vehicle.rotYXZ(partialTick);
        yaw = vehicle.getViewYRot(partialTick);
        world = position;
        local = toLocal(position.subtract(vehicle.position(partialTick).add(vehicle.centerOffset)));
    }

    private Vec3 toLocal(Vec3 delta) {
        return new Vec3(rotation.transformInverse(delta.toVector3f()));
    }

    private static Vec3 toWorld(AbstractVehicle vehicle, Vec3 local) {
        return vehicle.position().add(vehicle.centerOffset).add(vehicle.relativeRotDirection(local, false));
    }

    private static Map<Entity, VehicleSupport> supports(Level level) {
        return level.isClientSide() ? CLIENT : SERVER;
    }

    public static boolean isSupportedBy(Entity entity, AbstractVehicle vehicle) {
        VehicleSupport support = entity instanceof AbstractVehicle
                ? (entity.level().isClientSide() ? CLIENT_VEHICLES : VEHICLES).get(entity)
                : supports(entity.level()).get(entity);
        return support != null && support.vehicle == vehicle;
    }

    public static boolean isInterpolating(AbstractVehicle carried) {
        return carried.level().isClientSide() && CLIENT_VEHICLES.containsKey(carried);
    }

    public static void setCarrier(AbstractVehicle carried, AbstractVehicle carrier) {
        if (carrier == null || carried.isPassenger() || isSupportedBy(carrier, carried)) {
            if (VEHICLES.remove(carried) != null) {
                detach(carried);
            }
        } else if (!isSupportedBy(carried, carrier)) {
            VEHICLES.put(carried, new VehicleSupport(carrier, carried.position().add(carried.centerOffset), 1));
        }
    }

    public static PhysicsEngine.VehicleBox carrierBox(AbstractVehicle carried) {
        VehicleSupport support = VEHICLES.get(carried);
        return support != null && support.canCarry(carried) ? support.carrierBox : null;
    }

    private boolean canCarry(AbstractVehicle carried) {
        return carried.isAlive() && !carried.isPassenger() && carried.collision && !carried.noPhysics
                && vehicle.isAlive() && vehicle.collision && !vehicle.noPhysics && vehicle.level() == carried.level();
    }

    private boolean followVehicle(AbstractVehicle carried) {
        if (!canCarry(carried)) {
            if (!carried.isRemoved()) {
                detach(carried);
            }
            return false;
        }
        Vec3 center = carried.position().add(carried.centerOffset);
        local = local.add(toLocal(center.subtract(world)));
        rotation = vehicle.rotYXZ();
        world = vehicle.position().add(vehicle.centerOffset).add(new Vec3(rotation.transform(local.toVector3f())));
        float turn = Mth.wrapDegrees(vehicle.getYRot() - yaw);
        yaw = vehicle.getYRot();
        if (turn != 0) {
            carried.setYRot(carried.getYRot() + turn);
            carried.afterVehicleRot(0, turn, 0);
        }
        if (turn != 0 || world.distanceToSqr(center) > 1.0E-12) {
            carried.physicsEngine.applyPositionCorrection(world.subtract(center));
        }
        // 下一刻先按搬运前的相对位置检测支撑，避免两车更新顺序影响接地。
        carrierBox = new PhysicsEngine.VehicleBox(vehicle, vehicle.getMainCubeOBB().obb().copy());
        if (ticks++ % INTERVAL == 0) {
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> carried),
                    new ServerVehicleSupport(carried.getId(), vehicle.getId(), local, carried.getYRot() - yaw, 0, 0));
        }
        return true;
    }

    private static void detach(AbstractVehicle carried) {
        Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> carried),
                new ServerVehicleSupport(carried.getId(), -1, Vec3.ZERO, 0, 0, 0));
    }

    public static void receive(AbstractVehicle carried, ServerVehicleSupport message) {
        if (!(carried.level().getEntity(message.vehicleId()) instanceof AbstractVehicle vehicle)) {
            if (CLIENT_VEHICLES.remove(carried) != null) {
                carried.resumeInterpolation(INTERVAL);
            }
            return;
        }
        if (!isSupportedBy(carried, vehicle)) {
            CLIENT_VEHICLES.put(carried, new VehicleSupport(vehicle, carried.position().add(carried.centerOffset), 1));
        }
        VehicleSupport support = CLIENT_VEHICLES.get(carried);
        support.target = message;
        support.ticks = 0;
    }

    private boolean interpolateVehicle(AbstractVehicle carried) {
        if (!canCarry(carried)) {
            carried.resumeInterpolation(INTERVAL);
            return false;
        }
        // 只插值相对位移和航向，平台运动直接使用本刻已插值的姿态。
        float step = 1.0F / Math.max(1, INTERVAL - ticks++);
        local = local.lerp(target.position(), step);
        float turn = Mth.wrapDegrees(vehicle.getYRot() - yaw)
                + Mth.wrapDegrees(target.yaw() + yaw - carried.getYRot()) * step;
        yaw = vehicle.getYRot();
        carried.setYRot(carried.getYRot() + turn);
        carried.afterVehicleRot(carried.getXRot() - carried.xRotO, turn, carried.getZRot() - carried.zRotO);
        Vec3 center = carried.position().add(carried.centerOffset);
        carried.physicsEngine.applyPositionCorrection(toWorld(vehicle, local).subtract(center));
        return true;
    }

    public static boolean isFloor(Vec3 mtv) {
        return mtv.y > 0 && mtv.y * mtv.y >= mtv.horizontalDistanceSqr();
    }

    public static void attach(Entity entity, AbstractVehicle vehicle) {
        if (entity.getDeltaMovement().y > 0 || entity.level().isClientSide()
                && !(entity instanceof Player player && player.isLocalPlayer())) {
            return;
        }
        // pushEntities 在 updateOBBs 之前执行，碰撞盒仍对应上一刻的车体姿态。
        supports(entity.level()).computeIfAbsent(entity, e -> new VehicleSupport(vehicle, e.position(), 0));
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            if (event.level.isClientSide()) {
                CLIENT_VEHICLES.entrySet().removeIf(entry -> entry.getValue().vehicle.level() == event.level
                        && !entry.getValue().interpolateVehicle(entry.getKey()));
            } else {
                VEHICLES.entrySet().removeIf(entry -> entry.getValue().vehicle.level() == event.level
                        && !entry.getValue().followVehicle(entry.getKey()));
            }
            supports(event.level).entrySet().removeIf(entry -> entry.getValue().vehicle.level() == event.level
                    && !entry.getValue().tick(entry.getKey()));
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            supports(level).values().removeIf(support -> support.vehicle.level() == level);
            (level.isClientSide() ? CLIENT_VEHICLES : VEHICLES).values().removeIf(support -> support.vehicle.level() == level);
        }
    }

    private boolean tick(Entity entity) {
        boolean attached = entity.isAlive() && entity.level() == vehicle.level() && !entity.isPassenger()
                && vehicle.isAlive() && vehicle.collision && !vehicle.noPhysics
                && (target != null || !entity.noPhysics && !(entity instanceof LivingEntity living && living.isSleeping()));
        if (attached) {
            attached = follow(entity);
        }
        if (entity instanceof LivingEntity living && !living.level().isClientSide() && !living.isRemoved()
                && (ticks % INTERVAL == 0 || !attached)) {
            var message = new ServerVehicleSupport(living.getId(), attached ? vehicle.getId() : -1,
                    local, living.getYRot() - yaw, living.getYHeadRot() - yaw, living.getXRot());
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> living), message);
        }
        ticks++;
        return attached;
    }

    private boolean follow(Entity entity) {
        // 先在上一刻的车体系累积自主位移，再用本刻姿态还原。此时原版已算完步行动画，
        // 保留 xo 和 xOld 供相机和渲染插值，载具位移不会计入下一刻的步幅。
        Vec3 delta = entity.position().subtract(world);
        if (target == null && delta.lengthSqr() > MAX_MOVE_SQR) {
            return false;
        }
        local = local.add(toLocal(delta));
        // 用同一局部落点计算旋转带来的速度，排除行走和脚底高度修正。
        Vec3 previousOffset = new Vec3(rotation.transform(local.toVector3f()));
        rotation = vehicle.rotYXZ();
        Vec3 offset = new Vec3(rotation.transform(local.toVector3f()));
        world = vehicle.position().add(vehicle.centerOffset).add(offset);
        boolean grounded = true;
        if (target == null) {
            AABB box = entity.getBoundingBox().move(world.subtract(entity.position()));
            double lift = floorHeight(vehicle, box);
            grounded = Double.isFinite(lift) && entity.getDeltaMovement().y <= 0;
            if (grounded) {
                world = world.add(0, lift, 0);
                local = local.add(toLocal(new Vec3(0, lift, 0)));
                Vec3 velocity = entity.getDeltaMovement();
                entity.setDeltaMovement(velocity.x, 0, velocity.z);
            }
        }
        if (grounded) {
            float turn = Mth.wrapDegrees(vehicle.getYRot() - yaw);
            yaw = vehicle.getYRot();
            entity.setPos(world);
            entity.setYRot(entity.getYRot() + turn);
            if (entity instanceof LivingEntity living) {
                living.yBodyRot += turn;
                living.yHeadRot += turn;
            }
            // 玩家由本机计算惯性，其他实体由服务端计算，旁观端只插值结果。
            if (target == null && !(entity instanceof ServerPlayer)) {
                grounded = !applyInertia(entity, vehicle.getDeltaMovement().add(offset.subtract(previousOffset)));
            }
            entity.setOnGround(grounded);
            entity.verticalCollisionBelow = grounded;
            entity.fallDistance = 0;
        }
        if (entity.level().isClientSide() && target == null) {
            // 离车时沿用最后一次接触的局部坐标和朝向，避免把车速算入玩家位移。
            Channel.CHANNEL.sendToServer(new ClientVehicleSupport(vehicle.getId(), local,
                    entity.getYRot() - yaw, entity.getXRot(), grounded));
        } else if (entity instanceof ServerPlayer player) {
            player.connection.resetPosition();
            player.serverLevel().getChunkSource().move(player);
        }
        return grounded;
    }

    private boolean applyInertia(Entity entity, Vec3 velocity) {
        Vec3 previous = supportVelocity;
        supportVelocity = velocity;
        if (previous == null) {
            return false;
        }
        Vec3 inertia = previous.subtract(velocity);
        double acceleration = inertia.length();
        if (acceleration >= EJECT_ACCELERATION) {
            // 脱离时恢复世界速度，保留冲击前的大部分动量，稍微抬起避免立即重新吸附。
            Vec3 launch = previous.lerp(velocity, 0.2);
            double lift = Math.min(0.4, acceleration * 0.3);
            entity.addDeltaMovement(new Vec3(launch.x, Math.max(previous.y, velocity.y) + lift, launch.z));
            return true;
        }
        double horizontal = inertia.horizontalDistance();
        if (horizontal > SLIP_ACCELERATION) {
            // 超过静摩擦的部分交给原版移动，保留碰撞和摩擦衰减。
            entity.addDeltaMovement(inertia.multiply(1, 0, 1).scale(1 - SLIP_ACCELERATION / horizontal));
        }
        return false;
    }

    // 脚底稍向下探，恰好相切也算接触。沿竖直方向解穿透，斜面不会把静止的生物向外推。
    private static double floorHeight(AbstractVehicle vehicle, AABB box) {
        AABB probe = box.expandTowards(0, -SKIN, 0);
        double lift = Double.NEGATIVE_INFINITY;
        for (OBB obb : vehicle.getOBBs()) {
            if (!OBB.isColliding(obb, probe)) {
                continue;
            }
            Vec3 mtv = new Vec3(obb.calculateMTV(probe));
            if (isFloor(mtv)) {
                lift = Math.max(lift, mtv.lengthSqr() / mtv.y - SKIN);
            }
        }
        return lift;
    }

    public static void movePlayer(ServerPlayer player, ClientVehicleSupport message) {
        if (!(player.level().getEntity(message.vehicleId()) instanceof AbstractVehicle vehicle)
                || !vehicle.isAlive() || player.isSleeping()
                || !vehicle.collision || vehicle.noPhysics || player.noPhysics || player.isPassenger()
                || !player.isAlive() || !Float.isFinite(message.yaw()) || !Float.isFinite(message.pitch())) {
            return;
        }
        VehicleSupport support = SERVER.get(player);
        if (support == null ? !message.onGround() : support.vehicle != vehicle) {
            return;
        }
        Vec3 pos = toWorld(vehicle, message.position());
        Vec3 delta = pos.subtract(player.position());
        if (!Double.isFinite(delta.lengthSqr()) || delta.lengthSqr() > MAX_MOVE_SQR
                || message.onGround() && Math.abs(floorHeight(vehicle, player.getBoundingBox().move(delta))) > SKIN) {
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            return;
        }
        // 原版在 move 前读取脚下碰撞判断悬浮，此处只认服务端已验证的支撑面。
        if (message.onGround()) {
            player.verticalCollisionBelow = true;
        }
        // 交还原版校验碰撞、移动速度和待确认的传送，客户端不能直接指定服务端落点。
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(pos.x, pos.y, pos.z,
                message.yaw() + vehicle.getYRot(), message.pitch(), message.onGround()));
        if (player.position().distanceToSqr(pos) > 1.0E-6) {
            return;
        }
        if (message.onGround()) {
            SERVER.computeIfAbsent(player, entity -> new VehicleSupport(vehicle, entity.position(), 1));
        } else {
            SERVER.remove(player);
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player),
                    new ServerVehicleSupport(player.getId(), -1, Vec3.ZERO, 0, 0, 0));
        }
    }

    public static boolean isSupported(Player player) {
        return CLIENT.containsKey(player);
    }

    public static void onTeleport(Player player) {
        CLIENT.remove(player);
    }

    public static void receive(LivingEntity living, ServerVehicleSupport message) {
        if (living instanceof Player player && player.isLocalPlayer()) {
            return;
        }
        if (!(living.level().getEntity(message.vehicleId()) instanceof AbstractVehicle vehicle)) {
            CLIENT.remove(living);
            return;
        }
        if (!isSupportedBy(living, vehicle)) {
            // 首次接触从实体当前位置过渡，不覆盖上一帧的渲染位置。
            CLIENT.put(living, new VehicleSupport(vehicle, living.position(), 1));
        }
        VehicleSupport support = CLIENT.get(living);
        support.target = message;
        support.ticks = 0;
    }

    public static void interpolate(LivingEntity living) {
        VehicleSupport support = CLIENT.get(living);
        if (support == null || support.target == null || living.isPassenger()) {
            return;
        }
        // 只插值车内的行走和转头。原版相对移动包照常更新编解码基准，离车后可直接接续。
        ServerVehicleSupport target = support.target;
        Vec3 delta = target.position().subtract(support.local);
        // 每刻只交给原版本次的插值步长，离车后不会继续追逐旧的车内目标。
        float step = 1.0F / Math.max(1, INTERVAL - support.ticks);
        Vec3 pos = support.world.add(new Vec3(support.rotation.transform(delta.toVector3f())).scale(step));
        float yaw = Mth.rotLerp(step, living.getYRot(), target.yaw() + support.yaw);
        float pitch = Mth.lerp(step, living.getXRot(), target.pitch());
        living.lerpTo(pos.x, pos.y, pos.z, yaw, pitch, 1, false);
        living.lerpHeadTo(Mth.rotLerp(step, living.getYHeadRot(), target.headYaw() + support.yaw), 1);
    }

}

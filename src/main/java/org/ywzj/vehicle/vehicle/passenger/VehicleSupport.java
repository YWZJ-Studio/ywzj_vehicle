package org.ywzj.vehicle.vehicle.passenger;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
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

import java.util.IdentityHashMap;
import java.util.Map;

@Mod.EventBusSubscriber
public final class VehicleSupport {

    private static final Map<Entity, VehicleSupport> CLIENT = new IdentityHashMap<>();
    private static final Map<Entity, VehicleSupport> SERVER = new IdentityHashMap<>();
    private static final Map<AbstractVehicle, VehicleSupport> CLIENT_VEHICLES = new IdentityHashMap<>();
    private static final Map<AbstractVehicle, VehicleSupport> SERVER_VEHICLES = new IdentityHashMap<>();
    private static final int INTERVAL = 3;
    // 限制单次自主位移，载具本身的速度不计入
    private static final double MAX_MOVE_SQR = 4 * 4;
    private final AbstractVehicle vehicle;
    private Vec3 local;
    private Vec3 world;
    private Quaternionf rotation;
    private float yaw;
    private int ticks;
    private ServerVehicleSupport target;
    private Vec3 supportVelocity;
    private boolean ejected;
    private PhysicsEngine.VehicleBox carrierBox;

    private VehicleSupport(AbstractVehicle vehicle, Vec3 position, float partialTick) {
        this.vehicle = vehicle;
        resetFrame(position, partialTick);
    }

    private void resetFrame(Vec3 position, float partialTick) {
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

    private Vec3 updateWorldPosition() {
        rotation = vehicle.rotYXZ();
        Vec3 offset = new Vec3(rotation.transform(local.toVector3f()));
        world = vehicle.position().add(vehicle.centerOffset).add(offset);
        return offset;
    }

    private float updateYaw() {
        float turn = Mth.wrapDegrees(vehicle.getYRot() - yaw);
        yaw = vehicle.getYRot();
        return turn;
    }

    private static Map<Entity, VehicleSupport> supports(Level level) {
        return level.isClientSide() ? CLIENT : SERVER;
    }

    private static Map<AbstractVehicle, VehicleSupport> carriedVehicles(Level level) {
        return level.isClientSide() ? CLIENT_VEHICLES : SERVER_VEHICLES;
    }

    public static boolean isSupportedBy(Entity entity, AbstractVehicle vehicle) {
        Level level = entity.level();
        VehicleSupport support = entity instanceof AbstractVehicle ? carriedVehicles(level).get(entity) : supports(level).get(entity);
        return support != null && !support.ejected && support.vehicle == vehicle;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Level level = event.level;
        // 先搬运被承载的载具，再用更新后的车体姿态处理其上的实体
        carriedVehicles(level).entrySet().removeIf(entry -> entry.getValue().vehicle.level() == level
                && !entry.getValue().tickVehicle(entry.getKey()));
        supports(level).entrySet().removeIf(entry -> entry.getValue().vehicle.level() == level
                && !entry.getValue().tickEntity(entry.getKey()));
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            carriedVehicles(level).values().removeIf(support -> support.vehicle.level() == level);
            supports(level).values().removeIf(support -> support.vehicle.level() == level);
        }
    }

    private static boolean canSupport(AbstractVehicle vehicle, Entity entity) {
        return vehicle.isAlive() && vehicle.collision && !vehicle.noPhysics
                && entity.isAlive() && !entity.isPassenger() && entity.level() == vehicle.level();
    }

    public static void attach(Entity entity, AbstractVehicle vehicle) {
        if (entity.getDeltaMovement().y > 0 || entity.level().isClientSide()
                && !(entity instanceof Player player && player.isLocalPlayer())) {
            return;
        }
        // pushEntities 在 updateOBBs 之前执行，碰撞盒仍对应上一刻的车体姿态
        Map<Entity, VehicleSupport> map = supports(entity.level());
        VehicleSupport current = map.get(entity);
        if (current == null || current.ejected) {
            if (entity instanceof ItemEntity) {
                // 掉落物可能在载具之后更新，先消除下落速度，避免穿过车板
                entity.setDeltaMovement(entity.getDeltaMovement().multiply(1, 0, 1));
            }
            map.put(entity, new VehicleSupport(vehicle, entity.position(), 0));
        }
    }

    private boolean tickEntity(Entity entity) {
        boolean active = canSupport(vehicle, entity)
                && (target != null || !entity.noPhysics && !(entity instanceof LivingEntity living && living.isSleeping()));
        // 甩离车板后不再随车移动，离开车厢前仍要检查侧壁
        if (ejected) {
            if (!active || entity.onGround() || !vehicle.getBoundingBox().intersects(entity.getBoundingBox())) {
                return false;
            }
            new SupportCollision(entity, vehicle).clipInertia(vehicle.getDeltaMovement());
            return true;
        }
        boolean grounded = active && followEntity(entity);
        if (entity instanceof LivingEntity || entity instanceof ItemEntity) {
            sync(entity, grounded);
        }
        ticks++;
        return grounded || ejected;
    }

    private boolean followEntity(Entity entity) {
        // 客户端掉落物按车内坐标插值，不累加原版重力位移
        if (target != null && entity instanceof ItemEntity) {
            local = local.lerp(target.position(), interpolationStep());
            entity.setDeltaMovement(Vec3.ZERO);
            return moveWithVehicle(entity);
        }
        // 先按上一刻姿态累积自主位移，保留 xo 和 xOld 供原版插值
        Vec3 delta = entity.position().subtract(world);
        if (target == null && delta.lengthSqr() > MAX_MOVE_SQR) {
            return false;
        }
        local = local.add(toLocal(delta));
        boolean grounded = moveWithVehicle(entity);
        if (entity.level().isClientSide() && target == null) {
            // 离车时沿用最后一次接触的局部坐标和朝向，避免把车速算入玩家位移
            Channel.CHANNEL.sendToServer(new ClientVehicleSupport(vehicle.getId(), local,
                    entity.getYRot() - yaw, entity.getXRot(), grounded));
        } else if (entity instanceof ServerPlayer player) {
            player.connection.resetPosition();
            player.serverLevel().getChunkSource().move(player);
        }
        return grounded;
    }

    private boolean moveWithVehicle(Entity entity) {
        // 同一落点旋转前后的偏移差，排除行走和脚底高度修正
        boolean simulateInertia = target == null && !(entity instanceof ServerPlayer);
        Vec3 previousOffset = simulateInertia ? new Vec3(rotation.transform(local.toVector3f())) : Vec3.ZERO;
        Vec3 offset = updateWorldPosition();
        SupportCollision collision = new SupportCollision(entity, vehicle);
        if (!collision.follow(world.subtract(entity.position()), ticks > 0, target != null)) {
            return false;
        }
        float turn = updateYaw();
        // 车内坐标只计入实际修正量
        local = local.add(toLocal(entity.position().subtract(world)));
        world = entity.position();
        entity.setYRot(entity.getYRot() + turn);
        if (entity instanceof LivingEntity living) {
            living.yBodyRot += turn;
            living.yHeadRot += turn;
        }
        if (simulateInertia) {
            Vec3 velocity = vehicle.getDeltaMovement().add(offset.subtract(previousOffset));
            ejected = collision.applyInertia(supportVelocity, velocity);
            supportVelocity = velocity;
        }
        entity.setOnGround(!ejected);
        entity.verticalCollisionBelow = !ejected;
        entity.fallDistance = 0;
        return !ejected;
    }

    public static boolean isInterpolating(AbstractVehicle carried) {
        return carried.level().isClientSide() && CLIENT_VEHICLES.containsKey(carried);
    }

    public static Vec3 contactVelocity(AbstractVehicle carried, AbstractVehicle carrier) {
        if (carrier == null) {
            return Vec3.ZERO;
        }
        VehicleSupport support = SERVER_VEHICLES.get(carried);
        return support != null && support.vehicle == carrier ? support.supportVelocity : carrier.getDeltaMovement();
    }

    public static void setCarrier(AbstractVehicle carried, AbstractVehicle carrier) {
        if (carrier == null || carried.isPassenger() || isSupportedBy(carrier, carried)) {
            if (SERVER_VEHICLES.remove(carried) != null) {
                sendDetach(carried);
            }
        } else if (!isSupportedBy(carried, carrier)) {
            VehicleSupport support = new VehicleSupport(carrier, carried.position().add(carried.centerOffset), 1);
            support.supportVelocity = carrier.getDeltaMovement();
            SERVER_VEHICLES.put(carried, support);
        }
    }

    public static PhysicsEngine.VehicleBox carrierBox(AbstractVehicle carried) {
        VehicleSupport support = SERVER_VEHICLES.get(carried);
        return support != null && support.canCarry(carried) ? support.carrierBox : null;
    }

    /** 将支撑体上的点还原到本次接触求解的参考系，剔除尚未同步的共同平移和旋转。 */
    public static Vec3 carrierPointInSupportFrame(AbstractVehicle carried, Vec3 point) {
        VehicleSupport support = SERVER_VEHICLES.get(carried);
        if (support == null) {
            return point;
        }
        AbstractVehicle carrier = support.vehicle;
        Vec3 offset = point.subtract(carrier.position().add(carrier.centerOffset));
        Vec3 localPoint = carrier.relativeRotDirection(offset, true);
        return support.world.add(new Vec3(support.rotation.transform(localPoint.subtract(support.local).toVector3f())));
    }

    private boolean canCarry(AbstractVehicle carried) {
        return canSupport(vehicle, carried) && carried.collision && !carried.noPhysics;
    }

    private boolean tickVehicle(AbstractVehicle carried) {
        boolean attached = canCarry(carried);
        if (attached) {
            if (carried.level().isClientSide()) {
                interpolateVehicle(carried);
            } else {
                followVehicle(carried);
            }
        } else if (carried.level().isClientSide()) {
            carried.resumeInterpolation(INTERVAL);
        }
        sync(carried, attached);
        ticks++;
        return attached;
    }

    private void followVehicle(AbstractVehicle carried) {
        Vec3 center = carried.position().add(carried.centerOffset);
        // 首次接触前已按世界速度移动。两端更新完再建立相对坐标，避免重复积分。
        if (ticks == 0) {
            resetFrame(center, 1);
        } else {
            local = local.add(toLocal(center.subtract(world)));
            updateWorldPosition();
            // 同一局部位置在两次姿态下的位移包含转动分量，不包含相对运动。
            supportVelocity = world.subtract(center);
        }
        float turn = updateYaw();
        if (turn != 0) {
            carried.setYRot(carried.getYRot() + turn);
            carried.afterVehicleRot(0, turn, 0);
        }
        if (turn != 0 || world.distanceToSqr(center) > 1.0E-12) {
            carried.physicsEngine.applyPositionCorrection(world.subtract(center));
        }
        // 下一刻先按搬运前的相对位置检测支撑，避免两车更新顺序影响接地
        carrierBox = new PhysicsEngine.VehicleBox(vehicle, vehicle.getMainCubeOBB().obb().copy());
    }

    private void interpolateVehicle(AbstractVehicle carried) {
        // 只插值相对位移和航向，平台运动直接使用本刻已插值的姿态
        float step = interpolationStep();
        local = local.lerp(target.position(), step);
        float turn = Mth.wrapDegrees(vehicle.getYRot() - yaw)
                + Mth.wrapDegrees(target.yaw() + yaw - carried.getYRot()) * step;
        yaw = vehicle.getYRot();
        carried.setYRot(carried.getYRot() + turn);
        carried.afterVehicleRot(carried.getXRot() - carried.xRotO, turn, carried.getZRot() - carried.zRotO);
        Vec3 center = carried.position().add(carried.centerOffset);
        carried.physicsEngine.applyPositionCorrection(toWorld(vehicle, local).subtract(center));
    }

    public static boolean isSupported(Player player) {
        VehicleSupport support = CLIENT.get(player);
        return support != null && !support.ejected;
    }

    public static void onTeleport(Player player) {
        CLIENT.remove(player);
    }

    public static void movePlayer(ServerPlayer player, ClientVehicleSupport message) {
        if (!(player.level().getEntity(message.vehicleId()) instanceof AbstractVehicle vehicle)
                || !canSupport(vehicle, player) || player.noPhysics || player.isSleeping()
                || !Float.isFinite(message.yaw()) || !Float.isFinite(message.pitch())) {
            return;
        }
        VehicleSupport support = SERVER.get(player);
        if (support == null ? !message.onGround() : support.vehicle != vehicle) {
            return;
        }
        Vec3 pos = toWorld(vehicle, message.position());
        // 限制原始请求和修正后的位移，拒绝非有限值
        boolean valid = pos.distanceToSqr(player.position()) <= MAX_MOVE_SQR;
        if (valid && message.onGround()) {
            pos = SupportCollision.playerLanding(player, vehicle.getOBBs(), pos, support != null && support.ticks > 0);
            valid = pos != null && pos.distanceToSqr(player.position()) <= MAX_MOVE_SQR;
        }
        if (!valid) {
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            return;
        }
        // 原版在 move 前读取脚下碰撞判断悬浮，此处只认服务端已验证的支撑面
        if (message.onGround()) {
            player.verticalCollisionBelow = true;
        }
        // 交还原版校验碰撞、移动速度和待确认的传送，客户端不能直接指定服务端落点
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(pos.x, pos.y, pos.z,
                message.yaw() + vehicle.getYRot(), message.pitch(), message.onGround()));
        if (player.position().distanceToSqr(pos) > 1.0E-6) {
            return;
        }
        if (message.onGround()) {
            SERVER.computeIfAbsent(player, entity -> new VehicleSupport(vehicle, entity.position(), 1));
        } else {
            SERVER.remove(player);
            sendDetach(player);
        }
    }

    private void sync(Entity entity, boolean attached) {
        if (entity.level().isClientSide() || entity.isRemoved()) {
            return;
        }
        if (!attached) {
            sendDetach(entity);
        } else if (ticks % INTERVAL == 0) {
            float headYaw = entity instanceof LivingEntity living ? living.getYHeadRot() - yaw : 0;
            float pitch = entity instanceof LivingEntity ? entity.getXRot() : 0;
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity),
                    new ServerVehicleSupport(entity.getId(), vehicle.getId(), local, entity.getYRot() - yaw, headYaw, pitch));
        }
    }

    private static void sendDetach(Entity entity) {
        Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity),
                new ServerVehicleSupport(entity.getId(), -1, Vec3.ZERO, 0, 0, 0));
    }

    public static void receive(LivingEntity living, ServerVehicleSupport message) {
        if (!(living instanceof Player player && player.isLocalPlayer())) {
            receive(living, message, CLIENT);
        }
    }

    public static void receive(ItemEntity item, ServerVehicleSupport message) {
        receive(item, message, CLIENT);
    }

    public static void receive(AbstractVehicle carried, ServerVehicleSupport message) {
        receive(carried, message, CLIENT_VEHICLES);
    }

    private static <T extends Entity> void receive(T entity, ServerVehicleSupport message, Map<T, VehicleSupport> supports) {
        if (!(entity.level().getEntity(message.vehicleId()) instanceof AbstractVehicle vehicle)) {
            if (supports.remove(entity) != null && entity instanceof AbstractVehicle carried) {
                carried.resumeInterpolation(INTERVAL);
            }
            return;
        }
        VehicleSupport support = supports.get(entity);
        if (support == null || support.vehicle != vehicle || support.ejected) {
            // 首次接触从当前位置过渡，被承载载具使用车体中心
            Vec3 position = entity instanceof AbstractVehicle carried
                    ? carried.position().add(carried.centerOffset) : entity.position();
            support = new VehicleSupport(vehicle, position, 1);
            supports.put(entity, support);
        }
        support.target = message;
        support.ticks = 0;
    }

    private float interpolationStep() {
        return 1.0F / Math.max(1, INTERVAL - ticks);
    }

    public static void interpolate(LivingEntity living) {
        VehicleSupport support = CLIENT.get(living);
        if (support == null || support.target == null || living.isPassenger()) {
            return;
        }
        // 只插值车内的行走和转头。原版相对移动包照常更新编解码基准，离车后可直接接续。
        ServerVehicleSupport target = support.target;
        Vec3 delta = target.position().subtract(support.local);
        // 每刻只交给原版本次的插值步长，离车后不会继续追逐旧的车内目标
        float step = support.interpolationStep();
        Vec3 pos = support.world.add(new Vec3(support.rotation.transform(delta.toVector3f())).scale(step));
        float yaw = Mth.rotLerp(step, living.getYRot(), target.yaw() + support.yaw);
        float pitch = Mth.lerp(step, living.getXRot(), target.pitch());
        living.lerpTo(pos.x, pos.y, pos.z, yaw, pitch, 1, false);
        living.lerpHeadTo(Mth.rotLerp(step, living.getYHeadRot(), target.headYaw() + support.yaw), 1);
    }

}

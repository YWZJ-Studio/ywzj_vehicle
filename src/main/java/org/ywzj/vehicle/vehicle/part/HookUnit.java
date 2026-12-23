package org.ywzj.vehicle.vehicle.part;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.api.custom.sync.SyncDataSerializers;
import org.ywzj.vehicle.custom.part.data.PartUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.RenderHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;

import java.util.*;

public class HookUnit extends PartUnit<PartUnitData> {

    public static final float MIN_LENGTH = 0f;
    public static final float MAX_LENGTH = 16f;
    public static final float LENGTH_STEP = 0.5f;
    public static final double INTERACTION_DISTANCE = 4;
    private static final String PENDING_KEY = "ywzj_vehicle:pending_hook";
    private static final double DIRECTION_RESPONSE = 0.2;
    private static final double MAX_YAW_STEP = Math.toRadians(12);
    private static final double MAX_TILT_STEP = Math.toRadians(6);
    private static final double SPEED_EPSILON = 1.0E-6;
    private static final double TAUT_SLOP = 0.03;
    private static final Vec3[] PIVOT_AXES = {new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};
    private UUID connectedVehicle;
    private int connectedEntityId = -1;
    private String connectedPart = "";
    private String connectionId = "";
    private float length = MIN_LENGTH;
    private long lastTensionTick = -1;
    private long lastPivotTick = -1;
    private float towYawStep;
    private boolean taut;
    private float tautProgress;
    private float tautProgressO;
    private List<HookUnit> sockets = List.of(this);
    private HookUnit collector;
    private long slingTick = -1;
    private long lastSolveTick = -1;
    private Vec3 previousLocalAnchor;

    private record SlingLeg(HookUnit socket, HookUnit end, PhysicsEngine.JointAxis joint, double travel, double bias) {}

    public HookUnit(int index, AbstractVehicle vehicle, PartUnitData data) {
        super(index, vehicle, data);
        this.syncData.define(SyncDataSerializers.INT, value -> connectedEntityId = value, () -> connectedEntityId, -1);
        this.syncData.define(SyncDataSerializers.STRING, value -> connectedPart = value, () -> connectedPart, "");
        this.syncData.define(SyncDataSerializers.STRING, value -> connectionId = value, () -> connectionId, "");
        this.syncData.define(SyncDataSerializers.FLOAT, this::setLength, this::getLength, MIN_LENGTH);
        this.syncData.define(SyncDataSerializers.BOOLEAN, value -> taut = value, () -> taut, false);
        this.renderInVehicleStatus = false;
    }

    @Override
    public void combineAndInit(Map<String, PartUnit<?>> parts, AbstractVehicle vehicle) {
        super.combineAndInit(parts, vehicle);
        // 主钩提供挂点，子挂钩各自保存和同步一根链。
        List<HookUnit> ends = new ArrayList<>();
        ends.add(this);
        for (PartUnit<?> child : getSubPartUnits()) {
            if (child instanceof HookUnit hook && !ends.contains(hook)) {
                ends.add(hook);
            }
        }
        if (ends.size() > 1) {
            sockets = List.copyOf(ends);
            for (HookUnit end : ends) {
                end.collector = this;
            }
        }
    }

    public boolean hasConnection() {
        return sockets.stream().anyMatch(HookUnit::isConnected);
    }

    private HookUnit freeSocket() {
        for (HookUnit socket : sockets) {
            if (!socket.isConnected() && socket.isUsable()) {
                return socket;
            }
        }
        return null;
    }

    public boolean isConnected() {
        return !connectionId.isEmpty();
    }

    public boolean isUsable() {
        if (collector != null && collector != this) {
            return !isDetached() && !isDestroyed() && collector.isUsable();
        }
        return !isDetached() && !isDestroyed() && !vehicle.isDestroyed() && !vehicle.isRemoved()
                && structureGroup != null && !partCubeOBBs.isEmpty();
    }

    public float getLength() {
        return length;
    }

    private void setLength(float value) {
        value = Mth.clamp(value, MIN_LENGTH, MAX_LENGTH);
        if (length != value && (length == 0 || value == 0)) {
            lastPivotTick = lastTensionTick = -1;
            towYawStep = 0;
            taut = false;
        }
        length = value;
    }

    public Vec3 getAnchorPosition(float partialTick) {
        if (collector != null && collector != this) {
            return collector.getAnchorPosition(partialTick);
        }
        return worldPosition(getPivotOffset(), partialTick);
    }

    private Vec3 getTowRotationPivot() {
        return vehicle.physicsEngine.getCenterOfMass();
    }

    public HookUnit getConnectedHook() {
        Entity entity = vehicle.level() instanceof ServerLevel level
                ? (connectedVehicle == null ? null : level.getEntity(connectedVehicle))
                : vehicle.level().getEntity(connectedEntityId);
        if (entity instanceof AbstractVehicle other && other != vehicle) {
            PartUnit<?> part = other.getPartUnit(connectedPart).orElse(null);
            if (part instanceof HookUnit hook && isConnected() && connectionId.equals(hook.connectionId)
                    && id.equals(hook.connectedPart)) {
                boolean reciprocal = vehicle.level().isClientSide()
                        ? hook.connectedEntityId == vehicle.getId() : vehicle.getUUID().equals(hook.connectedVehicle);
                if (reciprocal) {
                    return hook;
                }
            }
        }
        return null;
    }

    public boolean ownsConnection() {
        HookUnit other = getConnectedHook();
        return other != null && vehicle.getUUID().compareTo(other.vehicle.getUUID()) < 0;
    }

    public boolean canInteract(Player player) {
        if (!isUsable() || !player.isAlive() || player.isSpectator() || player.level() != vehicle.level()) {
            return false;
        }
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(INTERACTION_DISTANCE));
        var hit = VectorUtil.hitObbPosition(player, start, end);
        return hit != null && hit.getLeft() == vehicle && VectorUtil.hitPartUnit(vehicle, start, end) == this;
    }

    @Override
    public boolean onInteract(Player player, InteractionHand hand) {
        if (!player.isHolding(Items.CHAIN) && !(hasConnection() && player.isShiftKeyDown())) {
            return true;
        }
        if (hand != InteractionHand.MAIN_HAND || vehicle.level().isClientSide() || !canInteract(player)) {
            return false;
        }
        CompoundTag playerData = player.getPersistentData();
        if (player.isShiftKeyDown() && hasConnection()) {
            for (HookUnit socket : sockets) {
                if (!socket.isConnected()) continue;
                socket.disconnect();
                if (!player.getAbilities().instabuild) {
                    player.getInventory().placeItemBackInInventory(new ItemStack(Items.CHAIN));
                }
            }
            playerData.remove(PENDING_KEY);
            tell(player, "disconnected");
            return false;
        }
        HookUnit socket = freeSocket();
        if (socket == null) {
            tell(player, "occupied");
            return false;
        }
        CompoundTag pending = playerData.getCompound(PENDING_KEY);
        HookUnit first = pendingHook(player, pending);
        if (first == socket) {
            playerData.remove(PENDING_KEY);
            tell(player, "cancelled");
        } else if (first == null) {
            CompoundTag selection = new CompoundTag();
            selection.putUUID("Vehicle", vehicle.getUUID());
            selection.putString("Part", socket.id);
            selection.putString("Dimension", vehicle.level().dimension().location().toString());
            playerData.put(PENDING_KEY, selection);
            tell(player, "selected");
        } else if (first.vehicle == vehicle || (first.collector != null && collector != null)) {
            tell(player, "same_vehicle");
        } else if (first.getAnchorPosition(1).distanceTo(getAnchorPosition(1)) > MAX_LENGTH) {
            tell(player, "too_far");
        } else {
            String token = UUID.randomUUID().toString();
            float initialLength = Math.max(LENGTH_STEP, (float) first.getAnchorPosition(1).distanceTo(getAnchorPosition(1)));
            socket.connectTo(first, token, initialLength);
            first.connectTo(socket, token, initialLength);
            if (collector != null) {
                collector.equalizeLengths(first.vehicle);
            } else if (first.collector != null) {
                first.collector.equalizeLengths(vehicle);
            }
            if (!player.getAbilities().instabuild) {
                var chainStack = player.getMainHandItem().is(Items.CHAIN)
                        ? player.getMainHandItem() : player.getOffhandItem();
                chainStack.shrink(1);
            }
            playerData.remove(PENDING_KEY);
            tell(player, "connected");
        }
        return false;
    }

    private static HookUnit pendingHook(Player player, CompoundTag pending) {
        if (!(player.level() instanceof ServerLevel level) || !pending.hasUUID("Vehicle")
                || !level.dimension().location().toString().equals(pending.getString("Dimension"))) {
            return null;
        }
        if (level.getEntity(pending.getUUID("Vehicle")) instanceof AbstractVehicle vehicle
                && vehicle.getPartUnit(pending.getString("Part")).orElse(null) instanceof HookUnit hook
                && hook.isUsable() && !hook.isConnected()) {
            return hook;
        }
        return null;
    }

    private void connectTo(HookUnit other, String token, float length) {
        connectedVehicle = other.vehicle.getUUID();
        connectedEntityId = other.vehicle.getId();
        connectedPart = other.id;
        connectionId = token;
        setLength(length);
        syncData.tick();
    }

    private void equalizeLengths(AbstractVehicle load) {
        float longest = LENGTH_STEP;
        for (HookUnit socket : sockets) {
            if (load.getUUID().equals(socket.connectedVehicle)) {
                longest = Math.max(longest, socket.length);
            }
        }
        for (HookUnit socket : sockets) {
            HookUnit end = socket.getConnectedHook();
            if (end != null && end.vehicle == load && socket.length != longest) {
                socket.setLength(longest);
                end.setLength(longest);
                socket.syncData.tick();
                end.syncData.tick();
            }
        }
    }

    public void adjustLength(Player player, boolean shorten) {
        if (vehicle.level().isClientSide() || !player.isShiftKeyDown() || !canInteract(player)) {
            return;
        }
        for (HookUnit socket : sockets) {
            socket.adjustChain(shorten);
        }
    }

    private void adjustChain(boolean shorten) {
        HookUnit other = getConnectedHook();
        if (other == null) {
            return;
        }
        // 初始链长可能不是半格的整数倍，保留最后一档软连接。
        float next = length + (shorten ? -LENGTH_STEP : LENGTH_STEP);
        boolean sling = collector != null || other.collector != null;
        setLength(sling || next > 0 ? Math.max(LENGTH_STEP, next) : 0);
        other.setLength(length);
        if (shorten && !sling) {
            enforceLength(other);
        }
        syncData.tick();
        other.syncData.tick();
    }

    public void disconnect() {
        HookUnit other = getConnectedHook();
        clearConnection();
        if (other != null) {
            other.clearConnection();
        }
    }

    private void clearConnection() {
        taut = false;
        tautProgress = tautProgressO = 0;
        lastTensionTick = -1;
        towYawStep = 0;
        connectedVehicle = null;
        connectedEntityId = -1;
        connectedPart = "";
        connectionId = "";
        setLength(MIN_LENGTH);
        syncData.tick();
    }

    @Override
    public void onRemoved() {
        if (!vehicle.level().isClientSide()) {
            if (vehicle.getRemovalReason() != null && vehicle.getRemovalReason().shouldDestroy()) {
                disconnect();
            }
        }
    }

    @Override
    public void tick() {
        if (vehicle.level().isClientSide()) {
            tautProgressO = tautProgress;
            tautProgress = Mth.approach(tautProgress, isConnected() && taut ? 1f : 0f, 0.2f);
            if (isConnected() && length == 0) {
                lastPivotTick = vehicle.level().getGameTime();
                HookUnit other = getConnectedHook();
                if (other != null && other.length == 0 && other.lastPivotTick == lastPivotTick
                        && isUsable() && other.isUsable()) {
                    // 两车独立插值后，按挂点对齐从车及其碰撞盒。
                    HookUnit follower = follows(other) ? this : other;
                    HookUnit leader = follower == this ? other : this;
                    Vec3 delta = leader.getAnchorPosition(1).subtract(follower.getAnchorPosition(1));
                    if (delta.lengthSqr() > SPEED_EPSILON * SPEED_EPSILON) {
                        follower.vehicle.physicsEngine.applyPositionCorrection(delta);
                    }
                }
            }
        }
        if (!vehicle.level().isClientSide() && isConnected()) {
            if (!isUsable()) {
                disconnect();
            } else {
                HookUnit other = getConnectedHook();
                if (other != null) {
                    connectedEntityId = other.vehicle.getId();
                    if (!other.isUsable()) {
                        disconnect();
                    } else {
                        if (ownsConnection()) {
                            other.setLength(length);
                        }
                        tickTow(other);
                    }
                } else if (connectedVehicle != null && ((ServerLevel) vehicle.level()).getEntity(connectedVehicle) != null) {
                    clearConnection();
                } else {
                    // 区块卸载时保留 UUID，等待另一端重新加载。
                    connectedEntityId = -1;
                    taut = false;
                    towYawStep = 0;
                }
            }
        }
        super.tick();
    }

    private boolean follows(HookUnit other) {
        if (vehicle.isVehicle() != other.vehicle.isVehicle()) {
            return other.vehicle.isVehicle();
        }
        return vehicle.getUUID().compareTo(other.vehicle.getUUID()) > 0;
    }

    @OnlyIn(Dist.CLIENT)
    public Vec3 getPivotRenderOffset(float partialTick) {
        if (length != 0 || !isConnected() || !isUsable()) {
            return Vec3.ZERO;
        }
        HookUnit other = getConnectedHook();
        if (other == null || other.length != 0 || !other.isUsable() || !follows(other)) {
            return Vec3.ZERO;
        }
        // 车体中心走直线插值，偏离中心的挂点随车身转动走圆弧。
        return other.getAnchorPosition(partialTick).subtract(getAnchorPosition(partialTick));
    }

    private void tickTow(HookUnit other) {
        if (collector != null || other.collector != null) {
            slingTick = vehicle.level().getGameTime();
            HookUnit hub = collector != null ? collector : other.collector;
            hub.tickSling(slingTick);
            return;
        }
        if (length == 0) {
            // 两端各自移动后，由本刻后更新的一端求解一次。
            lastPivotTick = vehicle.level().getGameTime();
            if (other.lastPivotTick == lastPivotTick) {
                tickPivot(other);
            }
            return;
        }
        Vec3 separation = other.getAnchorPosition(1).subtract(getAnchorPosition(1));
        double distance = separation.length();
        if (distance <= SPEED_EPSILON) {
            taut = false;
            other.taut = false;
            towYawStep = 0;
            other.towYawStep = 0;
            return;
        }
        if (distance >= length) {
            alignSuspendedToTow(separation.scale(1 / distance));
        }
        if (!ownsConnection()) {
            return;
        }
        separation = other.getAnchorPosition(1).subtract(getAnchorPosition(1));
        distance = separation.length();
        if (distance >= length && distance > SPEED_EPSILON) {
            Vec3 velocity = vehicle.getDeltaMovement();
            vehicle.physicsEngine.applyTowImpulse(other.vehicle.physicsEngine,
                    getAnchorPosition(1), other.getAnchorPosition(1));
            Vec3 change = vehicle.getDeltaMovement().subtract(velocity);
            if (change.lengthSqr() > SPEED_EPSILON * SPEED_EPSILON) {
                lastTensionTick = other.lastTensionTick = vehicle.level().getGameTime();
            }
        }
        long tensionTick = Math.max(lastTensionTick, other.lastTensionTick);
        boolean pulling = tensionTick >= 0 && vehicle.level().getGameTime() - tensionTick <= 2
                && distance >= length - TAUT_SLOP && distance > SPEED_EPSILON;
        double mass = vehicle.physicsEngine.physicsInfo.mass;
        double otherMass = other.vehicle.physicsEngine.physicsInfo.mass;
        if (pulling && mass > 0 && otherMass > 0 && Double.isFinite(mass + otherMass)) {
            double speed = Math.max(vehicle.getDeltaMovement().horizontalDistance(),
                    other.vehicle.getDeltaMovement().horizontalDistance());
            Vec3 pull = separation.scale(speed / distance);
            alignToTow(pull.scale(otherMass / (mass + otherMass)));
            other.alignToTow(pull.scale(-mass / (mass + otherMass)));
        } else {
            alignToTow(Vec3.ZERO);
            other.alignToTow(Vec3.ZERO);
        }
        enforceLength(other);
        taut = tensionTick >= 0 && vehicle.level().getGameTime() - tensionTick <= 2
                && getAnchorPosition(1).distanceTo(other.getAnchorPosition(1)) >= length - TAUT_SLOP;
        other.taut = taut;
    }

    private void tickSling(long tick) {
        if (lastSolveTick == tick) return;
        // 两端都更新完再统一求解，避免各根链分别把吊篮转向自己的挂点。
        Vec3 pin = getAnchorPosition(1);
        Vec3 local = structureGroup.globalTransform().offset();
        Vec3 travel = previousLocalAnchor != null && lastSolveTick == tick - 1
                ? new Vec3(vehicle.rotYXZ().transform(local.subtract(previousLocalAnchor).toVector3f()))
                : Vec3.ZERO;
        List<SlingLeg> legs = new ArrayList<>(sockets.size());
        for (HookUnit socket : sockets) {
            HookUnit end = socket.getConnectedHook();
            if (end == null || !socket.isUsable() || !end.isUsable()) continue;
            if (socket.slingTick != tick || end.slingTick != tick) return;
            Vec3 point = end.getAnchorPosition(1);
            Vec3 delta = point.subtract(pin);
            double extension = delta.length() - socket.length;
            socket.taut = end.taut = extension >= -TAUT_SLOP;
            if (socket.taut) {
                Vec3 axis = delta.normalize();
                var joint = vehicle.physicsEngine.jointAxis(end.vehicle.physicsEngine, pin, point, axis);
                double bias = Mth.clamp(extension * 0.25, -TAUT_SLOP, 0.12);
                legs.add(new SlingLeg(socket, end, joint, travel.dot(axis), bias));
            }
        }
        previousLocalAnchor = local;
        lastSolveTick = tick;
        if (legs.isEmpty()) return;

        // 各链只承受拉力，交替正反遍历，让其他链分担已施加的拉力。
        double[] tension = new double[legs.size()];
        for (int pass = 0; pass < 10; pass++) {
            for (int j = 0; j < legs.size(); j++) {
                int i = pass % 2 == 0 ? j : legs.size() - 1 - j;
                SlingLeg leg = legs.get(i);
                double relative = leg.joint.relativeSpeed() - leg.travel;
                double change = Math.max(-tension[i], (relative + leg.bias) / leg.joint.inverseEffectiveMass);
                if (Math.abs(change) < SPEED_EPSILON) continue;
                tension[i] += change;
                leg.joint.apply(change);
            }
        }
        for (int pass = 0; pass < 3; pass++) {
            for (SlingLeg leg : legs) leg.socket.enforceLength(leg.end);
        }
    }

    private void tickPivot(HookUnit other) {
        var a = vehicle.physicsEngine;
        var b = other.vehicle.physicsEngine;
        Vec3 anchor = getAnchorPosition(1);
        Vec3 otherAnchor = other.getAnchorPosition(1);
        // 消除挂点的相对速度，保留车体绕挂点转动的自由度。
        var joints = new PhysicsEngine.JointAxis[PIVOT_AXES.length];
        for (int i = 0; i < joints.length; i++) {
            joints[i] = a.jointAxis(b, anchor, otherAnchor, PIVOT_AXES[i]);
        }
        for (int pass = 0; pass < 3; pass++) {
            for (var joint : joints) {
                double relative = joint.relativeSpeed();
                if (Math.abs(relative) > SPEED_EPSILON) {
                    joint.apply(relative / joint.inverseEffectiveMass);
                }
            }
        }
        a.limitDistance(b, anchor, otherAnchor, 0);
    }

    private void alignToTow(Vec3 pullVelocity) {
        Vec3 arm = getAnchorPosition(1).subtract(getTowRotationPivot()).multiply(1, 0, 1);
        Vec3 horizontalPull = pullVelocity.multiply(1, 0, 1);
        boolean pulling = arm.lengthSqr() >= 1.0E-4
                && horizontalPull.lengthSqr() > SPEED_EPSILON * SPEED_EPSILON;
        double angle = 0;
        double targetStep = 0;
        if (pulling) {
            angle = Math.atan2(arm.cross(horizontalPull).y, arm.dot(horizontalPull));
            double maxStep = Math.min(MAX_YAW_STEP, horizontalPull.length() / arm.length());
            targetStep = Mth.clamp(angle * DIRECTION_RESPONSE, -maxStep, maxStep);
        }
        towYawStep += (float) ((targetStep - towYawStep) * DIRECTION_RESPONSE);
        if (pulling) {
            towYawStep = (float) Mth.clamp(towYawStep, -Math.abs(angle), Math.abs(angle));
        }
        if (Math.abs(towYawStep) <= SPEED_EPSILON) {
            towYawStep = 0;
            return;
        }
        vehicle.physicsEngine.rotateAround(getTowRotationPivot(), new Quaternionf().rotateY(towYawStep));
    }

    private boolean isSuspendedTow(Vec3 pullDirection) {
        return !vehicle.onGround() && !vehicle.isInWater() && pullDirection.y > SPEED_EPSILON;
    }

    private void alignSuspendedToTow(Vec3 pullDirection) {
        if (vehicle.hasSuspension() || !isSuspendedTow(pullDirection)) {
            return;
        }
        // 让重心逐渐落到受拉挂点下方，以挂点为支点补上俯仰和侧倾。
        Vec3 anchor = getAnchorPosition(1);
        vehicle.physicsEngine.alignDirection(anchor, anchor.subtract(vehicle.physicsEngine.getCenterOfMass()), pullDirection, DIRECTION_RESPONSE, MAX_TILT_STEP);
    }

    private void enforceLength(HookUnit other) {
        vehicle.physicsEngine.limitDistance(other.vehicle.physicsEngine, getAnchorPosition(1), other.getAnchorPosition(1), length);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = super.serializeNBT();
        if (isConnected() && connectedVehicle != null) {
            tag.putUUID("HookVehicle", connectedVehicle);
            tag.putString("HookPart", connectedPart);
            tag.putString("HookConnection", connectionId);
            tag.putFloat("HookLength", length);
            // 实体 ID 供客户端生成时定位，服务端始终通过 UUID 恢复连接。
            tag.putInt("HookEntityId", connectedEntityId);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        super.deserializeNBT(tag);
        connectedVehicle = tag.hasUUID("HookVehicle") ? tag.getUUID("HookVehicle") : null;
        connectedPart = tag.getString("HookPart");
        connectionId = connectedVehicle == null ? "" : tag.getString("HookConnection");
        connectedEntityId = tag.contains("HookEntityId") ? tag.getInt("HookEntityId") : -1;
        setLength(tag.contains("HookLength") ? tag.getFloat("HookLength") : LENGTH_STEP);
    }

    private static void tell(Player player, String key) {
        player.displayClientMessage(Component.translatable("tips.hook." + key), true);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, float partialTick) {
        HookUnit other = getConnectedHook();
        if (length == 0 || other == null || !isUsable() || !other.isUsable() || !ownsConnection()) {
            return;
        }
        Vec3 start = getAnchorPosition(partialTick);
        Vec3 end = other.getAnchorPosition(partialTick);
        Quaternionf inverse = vehicle.rotYXZ(partialTick).conjugate();
        Vec3 origin = vehicle.position(partialTick).add(vehicle.centerOffset);
        Vector3f right = new Vector3f(1, 0, 0).rotate(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        inverse.transform(right);
        var builder = buffer.getBuffer(RenderType.entityCutoutNoCull(YwzjVehicle.resourceLocation("minecraft:textures/block/chain.png")));
        int segments = Math.max(1, Mth.ceil(length));
        double distance = start.distanceTo(end);
        double sag = Math.min(3, Math.sqrt(Math.max(0, length * length - distance * distance)) * 0.5);
        float progress = Mth.lerp(partialTick, tautProgressO, tautProgress);
        sag *= 1 - progress * progress * (3 - 2 * progress);
        Vec3 previous = start;
        for (int i = 1; i <= segments; i++) {
            double t = (double) i / segments;
            Vec3 next = start.lerp(end, t).add(0, -4 * sag * t * (1 - t), 0);
            Vec3 a = new Vec3(inverse.transform(previous.subtract(origin).toVector3f())).add(vehicle.centerOffset);
            Vec3 b = new Vec3(inverse.transform(next.subtract(origin).toVector3f())).add(vehicle.centerOffset);
            RopeUnit.renderSegment(builder, poseStack.last().pose(), a, b, right, light);
            previous = next;
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void renderTips(GuiGraphics graphics) {
        if (!isUsable()) {
            return;
        }
        List<RenderHelper.TipRow> rows = new ArrayList<>();
        List<Component> hints = new ArrayList<>();
        if (freeSocket() != null) {
            hints.add(Component.translatable("tips.hook.connect"));
        }
        if (hasConnection()) {
            for (HookUnit socket : sockets) {
                if (!socket.isConnected()) continue;
                Component status = socket.length == 0 ? Component.translatable("tips.hook.pivot")
                        : Component.translatable("tips.hook.length", String.format(Locale.ROOT, "%.1f", socket.length));
                rows.add(new RenderHelper.TipRow(status, false));
            }
            hints.add(Component.translatable("tips.hook.scroll"));
            hints.add(Component.translatable("tips.hook.disconnect"));
        }
        RenderHelper.renderTipsPanel(graphics, getName(), rows, hints);
    }

}

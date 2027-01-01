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
import org.ywzj.vehicle.custom.part.data.HookUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.RenderHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class HookUnit extends PartUnit<HookUnitData> {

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
    private final Chain[] chains;
    private long lastTick = -1;
    private long lastSolveTick = -1;
    private Vec3 previousLocalAnchor;

    private record SlingLeg(float length, HookUnit end, PhysicsEngine.JointAxis joint, double travel, double bias) {}

    public HookUnit(int index, AbstractVehicle vehicle, HookUnitData data) {
        super(index, vehicle, data);
        this.chains = new Chain[data.getMaxConnections()];
        // 每条链各用一组原有字段，两端按相同顺序注册
        for (int i = 0; i < chains.length; i++) {
            chains[i] = new Chain(this);
        }
        this.renderInVehicleStatus = false;
    }

    public boolean hasConnection() {
        return connectionCount() > 0;
    }

    private int connectionCount() {
        int count = 0;
        for (Chain chain : chains) {
            if (chain.isConnected()) count++;
        }
        return count;
    }

    private Chain freeChain() {
        for (Chain chain : chains) {
            if (!chain.isConnected()) {
                return chain;
            }
        }
        return null;
    }

    private Chain findChain(HookUnit other) {
        for (Chain chain : chains) {
            if (!chain.isConnected() || !chain.connectedPart.equals(other.id)) {
                continue;
            }
            boolean matches = vehicle.level().isClientSide()
                    ? chain.connectedEntityId == other.vehicle.getId() : other.vehicle.getUUID().equals(chain.connectedVehicle);
            if (matches) {
                return chain;
            }
        }
        return null;
    }

    public boolean isUsable() {
        return !isDetached() && !isDestroyed() && !vehicle.isDestroyed() && !vehicle.isRemoved()
                && structureGroup != null && !partCubeOBBs.isEmpty();
    }

    public Vec3 getAnchorPosition(float partialTick) {
        return worldPosition(getPivotOffset(), partialTick);
    }

    private Vec3 getTowRotationPivot() {
        return vehicle.physicsEngine.getCenterOfMass();
    }

    private boolean ownsConnection(HookUnit other) {
        return vehicle.getUUID().compareTo(other.vehicle.getUUID()) < 0;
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
            int count = connectionCount();
            disconnect();
            if (!player.getAbilities().instabuild) {
                player.getInventory().placeItemBackInInventory(new ItemStack(Items.CHAIN, count));
            }
            playerData.remove(PENDING_KEY);
            tell(player, "disconnected");
            return false;
        }
        HookUnit first = pendingHook(player, playerData.getCompound(PENDING_KEY));
        Chain chain = freeChain();
        Chain other = first == null ? null : first.freeChain();
        if (first == this) {
            playerData.remove(PENDING_KEY);
            tell(player, "cancelled");
        } else if (chain == null) {
            tell(player, "occupied");
        } else if (first == null) {
            CompoundTag selection = new CompoundTag();
            selection.putUUID("Vehicle", vehicle.getUUID());
            selection.putString("Part", id);
            selection.putString("Dimension", vehicle.level().dimension().location().toString());
            playerData.put(PENDING_KEY, selection);
            tell(player, "selected");
        } else if (first.vehicle == vehicle) {
            tell(player, "same_vehicle");
        } else if (other == null || findChain(first) != null || first.findChain(this) != null) {
            tell(player, "occupied");
        } else if (first.getAnchorPosition(1).distanceTo(getAnchorPosition(1)) > MAX_LENGTH) {
            tell(player, "too_far");
        } else {
            String token = UUID.randomUUID().toString();
            float length = Math.max(LENGTH_STEP, (float) first.getAnchorPosition(1).distanceTo(getAnchorPosition(1)));
            chain.connectTo(first, token, length);
            other.connectTo(this, token, length);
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
                && hook.isUsable()) {
            return hook;
        }
        return null;
    }

    public void adjustLength(Player player, boolean shorten) {
        if (vehicle.level().isClientSide() || !player.isShiftKeyDown() || !canInteract(player)) {
            return;
        }
        for (Chain chain : chains) {
            if (shorten && chain.length == 0) {
                continue;
            }
            Chain end = chain.other();
            if (end == null) {
                continue;
            }
            float next = chain.length + (shorten ? -LENGTH_STEP : LENGTH_STEP);
            // 已有支撑约束时，缩短自由长度只消除松弛量，不强制改变接触姿态。
            boolean supported = getSupportedEnd(end.hook) != null;
            if (shorten && supported) {
                float distance = (float) getAnchorPosition(1).distanceTo(end.hook.getAnchorPosition(1));
                next = Math.max(next, Math.min(distance, chain.length));
            }
            boolean keepFlexible = supported || getSlingHook(end.hook) != null;
            chain.setLength(keepFlexible || next > 0 ? Math.max(LENGTH_STEP, next) : 0);
            end.setLength(chain.length);
            if (shorten && !keepFlexible) {
                enforceLength(end.hook, chain.length);
            }
            end.hook.syncData.tick();
        }
        syncData.tick();
    }

    public void disconnect() {
        for (Chain chain : chains) {
            if (chain.isConnected()) chain.disconnect();
        }
        syncData.tick();
    }

    @Override
    public void onRemoved() {
        if (!vehicle.level().isClientSide() && vehicle.getRemovalReason() != null && vehicle.getRemovalReason().shouldDestroy()) {
            disconnect();
        }
    }

    @Override
    public void tick() {
        lastTick = vehicle.level().getGameTime();
        for (Chain chain : chains) {
            if (!chain.isConnected()) {
                continue;
            }
            if (vehicle.level().isClientSide()) {
                chain.tautProgressO = chain.tautProgress;
                chain.tautProgress = Mth.approach(chain.tautProgress, chain.taut ? 1f : 0f, 0.2f);
                if (chain.length != 0) {
                    continue;
                }
                Chain end = chain.other();
                if (end == null || end.length != 0 || end.hook.lastTick != lastTick
                        || !isUsable() || !end.hook.isUsable()) {
                    continue;
                }
                // 两车独立插值后，按挂点对齐从车及其碰撞盒
                HookUnit follower = follows(end.hook) ? this : end.hook;
                HookUnit leader = follower == this ? end.hook : this;
                Vec3 delta = leader.getAnchorPosition(1).subtract(follower.getAnchorPosition(1));
                if (delta.lengthSqr() > SPEED_EPSILON * SPEED_EPSILON) {
                    follower.vehicle.physicsEngine.applyPositionCorrection(delta);
                }
            } else if (!isUsable()) {
                chain.disconnect();
            } else {
                Chain end = chain.other();
                if (end != null && !end.hook.isUsable()) {
                    chain.disconnect();
                } else if (end != null) {
                    chain.connectedEntityId = end.hook.vehicle.getId();
                    if (ownsConnection(end.hook)) {
                        end.setLength(chain.length);
                    }
                    tickTow(chain, end);
                } else if (((ServerLevel) vehicle.level()).getEntity(chain.connectedVehicle) != null) {
                    chain.clear();
                } else {
                    // 区块卸载时保留 UUID，等待另一端重新加载
                    chain.connectedEntityId = -1;
                    chain.taut = false;
                    chain.towYawStep = 0;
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
        if (!isUsable()) {
            return Vec3.ZERO;
        }
        for (Chain chain : chains) {
            if (!chain.isConnected() || chain.length != 0) {
                continue;
            }
            Chain end = chain.other();
            if (end != null && end.length == 0 && end.hook.isUsable() && follows(end.hook)) {
                // 车体中心走直线插值，偏离中心的挂点随车身转动走圆弧
                return end.hook.getAnchorPosition(partialTick).subtract(getAnchorPosition(partialTick));
            }
        }
        return Vec3.ZERO;
    }

    private boolean hasMovableAnchor() {
        return basePartUnit instanceof RotatableUnit<?>;
    }

    private HookUnit getSlingHook(HookUnit other) {
        // 可动锚点具有独立于刚体的位移，共用锚点的距离约束需要联合求解。
        boolean moving = hasMovableAnchor();
        boolean otherMoving = other.hasMovableAnchor();
        if (moving != otherMoving) {
            return moving ? this : other;
        }
        boolean multi = connectionCount() > 1;
        boolean otherMulti = other.connectionCount() > 1;
        if (multi != otherMulti) {
            return multi ? this : other;
        }
        if (!moving && !multi) {
            return null;
        }
        return ownsConnection(other) ? this : other;
    }

    private HookUnit getSupportedEnd(HookUnit other) {
        if (hasMovableAnchor() || other.hasMovableAnchor()) {
            return null;
        }
        if (VehicleSupport.isSupportedBy(vehicle, other.vehicle)) {
            return this;
        }
        if (VehicleSupport.isSupportedBy(other.vehicle, vehicle)) {
            return other;
        }
        return null;
    }

    private void tickTow(Chain chain, Chain end) {
        HookUnit other = end.hook;
        HookUnit supported = chain.length > 0 ? getSupportedEnd(other) : null;
        HookUnit hub = getSlingHook(other);
        if (chain.length == 0 || supported != null || hub != null) {
            // 两端各自移动后，由本刻后更新的一端求解一次
            if (other.lastTick != lastTick) {
                return;
            }
            if (chain.length == 0) {
                tickPivot(other);
            } else if (supported != null) {
                HookUnit carrier = supported == this ? other : this;
                Vec3 anchor = VehicleSupport.carrierPointInSupportFrame(supported.vehicle, carrier.getAnchorPosition(1));
                Vec3 separation = supported.getAnchorPosition(1).subtract(anchor);
                chain.towYawStep = end.towYawStep = 0;
                chain.lastTensionTick = end.lastTensionTick = -1;
                chain.taut = end.taut = separation.length() >= chain.length - TAUT_SLOP;
                supported.vehicle.physicsEngine.limitDistanceOnSupport(separation, chain.length);
            } else {
                hub.tickSling(lastTick);
            }
            return;
        }
        Vec3 separation = other.getAnchorPosition(1).subtract(getAnchorPosition(1));
        double distance = separation.length();
        if (distance <= SPEED_EPSILON) {
            chain.taut = false;
            end.taut = false;
            chain.towYawStep = 0;
            end.towYawStep = 0;
            return;
        }
        if (distance >= chain.length) {
            alignSuspendedToTow(separation.scale(1 / distance));
        }
        if (!ownsConnection(other)) {
            return;
        }
        separation = other.getAnchorPosition(1).subtract(getAnchorPosition(1));
        distance = separation.length();
        if (distance >= chain.length && distance > SPEED_EPSILON) {
            Vec3 velocity = vehicle.getDeltaMovement();
            vehicle.physicsEngine.applyTowImpulse(other.vehicle.physicsEngine,
                    getAnchorPosition(1), other.getAnchorPosition(1));
            Vec3 change = vehicle.getDeltaMovement().subtract(velocity);
            if (change.lengthSqr() > SPEED_EPSILON * SPEED_EPSILON) {
                chain.lastTensionTick = end.lastTensionTick = lastTick;
            }
        }
        long tensionTick = Math.max(chain.lastTensionTick, end.lastTensionTick);
        boolean pulling = tensionTick >= 0 && lastTick - tensionTick <= 2
                && distance >= chain.length - TAUT_SLOP && distance > SPEED_EPSILON;
        double mass = vehicle.physicsEngine.physicsInfo.mass;
        double otherMass = other.vehicle.physicsEngine.physicsInfo.mass;
        if (pulling && mass > 0 && otherMass > 0 && Double.isFinite(mass + otherMass)) {
            double speed = Math.max(vehicle.getDeltaMovement().horizontalDistance(),
                    other.vehicle.getDeltaMovement().horizontalDistance());
            Vec3 pull = separation.scale(speed / distance);
            alignToTow(chain, pull.scale(otherMass / (mass + otherMass)));
            other.alignToTow(end, pull.scale(-mass / (mass + otherMass)));
        } else {
            alignToTow(chain, Vec3.ZERO);
            other.alignToTow(end, Vec3.ZERO);
        }
        enforceLength(other, chain.length);
        chain.taut = tensionTick >= 0 && lastTick - tensionTick <= 2
                && getAnchorPosition(1).distanceTo(other.getAnchorPosition(1)) >= chain.length - TAUT_SLOP;
        end.taut = chain.taut;
    }

    private void tickSling(long tick) {
        if (lastSolveTick == tick) {
            return;
        }
        // 两端都更新完再统一求解，避免各根链分别把车身转向自己的挂点
        Vec3 pin = getAnchorPosition(1);
        Vec3 local = structureGroup.globalTransform().offset();
        Vec3 travel = previousLocalAnchor != null && lastSolveTick == tick - 1
                ? new Vec3(vehicle.rotYXZ().transform(local.subtract(previousLocalAnchor).toVector3f()))
                : Vec3.ZERO;
        List<SlingLeg> legs = new ArrayList<>(chains.length);
        for (Chain chain : chains) {
            if (chain.length == 0) {
                continue;
            }
            Chain end = chain.other();
            if (end == null || !end.hook.isUsable() || getSupportedEnd(end.hook) != null || getSlingHook(end.hook) != this) {
                continue;
            }
            if (end.hook.lastTick != tick) {
                return;
            }
            Vec3 point = end.hook.getAnchorPosition(1);
            Vec3 delta = point.subtract(pin);
            double extension = delta.length() - chain.length;
            chain.taut = end.taut = extension >= -TAUT_SLOP;
            if (chain.taut) {
                Vec3 axis = delta.normalize();
                var joint = vehicle.physicsEngine.jointAxis(end.hook.vehicle.physicsEngine, pin, point, axis);
                double bias = Mth.clamp(extension * 0.25, -TAUT_SLOP, 0.12);
                legs.add(new SlingLeg(chain.length, end.hook, joint, travel.dot(axis), bias));
            }
        }
        previousLocalAnchor = local;
        lastSolveTick = tick;
        if (legs.isEmpty()) {
            return;
        }

        // 各链只承受拉力，交替正反遍历，让其他链分担已施加的拉力
        double[] tension = new double[legs.size()];
        for (int pass = 0; pass < 10; pass++) {
            for (int j = 0; j < legs.size(); j++) {
                int i = pass % 2 == 0 ? j : legs.size() - 1 - j;
                SlingLeg leg = legs.get(i);
                double relative = leg.joint.relativeSpeed() - leg.travel;
                double change = Math.max(-tension[i], (relative + leg.bias) / leg.joint.inverseEffectiveMass);
                if (Math.abs(change) < SPEED_EPSILON) {
                    continue;
                }
                tension[i] += change;
                leg.joint.apply(change);
            }
        }
        for (int pass = 0; pass < 3; pass++) {
            for (SlingLeg leg : legs) enforceLength(leg.end, leg.length);
        }
    }

    private void tickPivot(HookUnit other) {
        var a = vehicle.physicsEngine;
        var b = other.vehicle.physicsEngine;
        Vec3 anchor = getAnchorPosition(1);
        Vec3 otherAnchor = other.getAnchorPosition(1);
        // 消除挂点的相对速度，保留车体绕挂点转动的自由度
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

    private void alignToTow(Chain chain, Vec3 pullVelocity) {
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
        chain.towYawStep += (float) ((targetStep - chain.towYawStep) * DIRECTION_RESPONSE);
        if (pulling) {
            chain.towYawStep = (float) Mth.clamp(chain.towYawStep, -Math.abs(angle), Math.abs(angle));
        }
        if (Math.abs(chain.towYawStep) <= SPEED_EPSILON) {
            chain.towYawStep = 0;
            return;
        }
        vehicle.physicsEngine.rotateAround(getTowRotationPivot(), new Quaternionf().rotateY(chain.towYawStep));
    }

    private boolean isSuspendedTow(Vec3 pullDirection) {
        return !vehicle.onGround() && !vehicle.isInWater() && pullDirection.y > SPEED_EPSILON;
    }

    private void alignSuspendedToTow(Vec3 pullDirection) {
        if (vehicle.hasSuspension() || !isSuspendedTow(pullDirection)) {
            return;
        }
        // 让重心逐渐落到受拉挂点下方，以挂点为支点补上俯仰和侧倾
        Vec3 anchor = getAnchorPosition(1);
        vehicle.physicsEngine.alignDirection(anchor, anchor.subtract(vehicle.physicsEngine.getCenterOfMass()), pullDirection, DIRECTION_RESPONSE, MAX_TILT_STEP);
    }

    private void enforceLength(HookUnit other, float length) {
        vehicle.physicsEngine.limitDistance(other.vehicle.physicsEngine, getAnchorPosition(1), other.getAnchorPosition(1), length);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = super.serializeNBT();
        // 保留空位，拆掉前一条链后，后面的链仍对应原来的同步字段
        for (int i = 0; i < chains.length; i++) {
            Chain chain = chains[i];
            if (!chain.isConnected() || chain.connectedVehicle == null) {
                continue;
            }
            CompoundTag data = new CompoundTag();
            data.putUUID("Vehicle", chain.connectedVehicle);
            data.putString("Part", chain.connectedPart);
            data.putString("Connection", chain.connectionId);
            data.putFloat("Length", chain.length);
            data.putInt("EntityId", chain.connectedEntityId);
            tag.put("Chain" + i, data);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        super.deserializeNBT(tag);
        for (int i = 0; i < chains.length; i++) {
            Chain chain = chains[i];
            chain.clear();
            CompoundTag data = tag.getCompound("Chain" + i);
            if (!data.hasUUID("Vehicle")) {
                continue;
            }
            chain.connectedVehicle = data.getUUID("Vehicle");
            chain.connectedPart = data.getString("Part");
            chain.connectionId = data.getString("Connection");
            chain.connectedEntityId = data.getInt("EntityId");
            chain.setLength(data.getFloat("Length"));
        }
    }

    private static void tell(Player player, String key) {
        player.displayClientMessage(Component.translatable("tips.hook." + key), true);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, float partialTick) {
        if (!isUsable()) {
            return;
        }
        for (Chain chain : chains) {
            if (chain.length == 0) {
                continue;
            }
            Chain end = chain.other();
            if (end != null && end.hook.isUsable() && ownsConnection(end.hook)) {
                renderChain(chain, end.hook, poseStack, buffer, light, partialTick);
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void renderChain(Chain chain, HookUnit other, PoseStack poseStack, MultiBufferSource buffer, int light, float partialTick) {
        float length = chain.length;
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
        float progress = Mth.lerp(partialTick, chain.tautProgressO, chain.tautProgress);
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
        if (freeChain() != null) {
            hints.add(Component.translatable("tips.hook.connect"));
        }
        for (Chain chain : chains) {
            if (!chain.isConnected()) {
                continue;
            }
            Component status = chain.length == 0 ? Component.translatable("tips.hook.pivot")
                    : Component.translatable("tips.hook.length", String.format(Locale.ROOT, "%.1f", chain.length));
            rows.add(new RenderHelper.TipRow(status, false));
        }
        if (hasConnection()) {
            hints.add(Component.translatable("tips.hook.scroll"));
            hints.add(Component.translatable("tips.hook.disconnect"));
        }
        RenderHelper.renderTipsPanel(graphics, getName(), rows, hints);
    }

    private static class Chain {

        private final HookUnit hook;
        private UUID connectedVehicle;
        private int connectedEntityId = -1;
        private String connectedPart = "";
        private String connectionId = "";
        private float length = MIN_LENGTH;
        private long lastTensionTick = -1;
        private float towYawStep;
        private boolean taut;
        private float tautProgress;
        private float tautProgressO;

        private Chain(HookUnit hook) {
            this.hook = hook;
            hook.syncData.define(SyncDataSerializers.INT, value -> connectedEntityId = value, () -> connectedEntityId, -1);
            hook.syncData.define(SyncDataSerializers.STRING, value -> connectedPart = value, () -> connectedPart, "");
            hook.syncData.define(SyncDataSerializers.STRING, value -> connectionId = value, () -> connectionId, "");
            hook.syncData.define(SyncDataSerializers.FLOAT, this::setLength, () -> length, MIN_LENGTH);
            hook.syncData.define(SyncDataSerializers.BOOLEAN, value -> taut = value, () -> taut, false);
        }

        private boolean isConnected() {
            return !connectionId.isEmpty();
        }

        private Chain other() {
            if (!isConnected()) {
                return null;
            }
            Entity entity = hook.vehicle.level() instanceof ServerLevel level
                    ? level.getEntity(connectedVehicle) : hook.vehicle.level().getEntity(connectedEntityId);
            if (entity instanceof AbstractVehicle other && other != hook.vehicle
                    && other.getPartUnit(connectedPart).orElse(null) instanceof HookUnit target) {
                Chain end = target.findChain(hook);
                if (end != null && connectionId.equals(end.connectionId)) {
                    return end;
                }
            }
            return null;
        }

        private void connectTo(HookUnit other, String token, float length) {
            connectedVehicle = other.vehicle.getUUID();
            connectedEntityId = other.vehicle.getId();
            connectedPart = other.id;
            connectionId = token;
            setLength(length);
            hook.syncData.tick();
        }

        private void setLength(float value) {
            value = Mth.clamp(value, MIN_LENGTH, MAX_LENGTH);
            if (length != value && (length == 0 || value == 0)) {
                lastTensionTick = -1;
                towYawStep = 0;
                taut = false;
                tautProgress = tautProgressO = 0;
            }
            length = value;
        }

        private void disconnect() {
            Chain end = other();
            clear();
            if (end != null) {
                end.clear();
                end.hook.syncData.tick();
            }
        }

        private void clear() {
            taut = false;
            tautProgress = tautProgressO = 0;
            lastTensionTick = -1;
            towYawStep = 0;
            connectedVehicle = null;
            connectedEntityId = -1;
            connectedPart = "";
            connectionId = "";
            length = MIN_LENGTH;
        }

    }

}

package org.ywzj.vehicle.vehicle.context;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.all.AllDamageTypes;
import org.ywzj.vehicle.api.scripts.ParticleUtil.ParticleOptionsWrapper;
import org.ywzj.vehicle.api.scripts.math.ScriptVec3;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.util.SoundUtil;
import org.ywzj.vehicle.vehicle.control.ControlUnit;
import org.ywzj.vehicle.vehicle.part.*;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;
import org.ywzj.vehicle.vehicle.weapon.AbstractVehicleWeapon;
import org.ywzj.vehicle.vehicle.weapon.VehicleWeaponAgent;

import java.util.List;
import java.util.function.Predicate;

/**
 * 载具逻辑脚本与动画脚本共用的接口。插值查询默认取当前刻的值，动画脚本按帧更新插值进度。
 * 距离用格，速度用格/刻，角度用度。槽位、武器和碰撞盒的索引均从 0 开始。
 * 修改车体、部件、容器和方块的操作在服务端生效。按坐标读写方块时向下取整，只访问已加载的区块。
 */
public class VehicleContext<E extends AbstractVehicle> extends BaseScriptContext {

    protected final E entity;

    public VehicleContext(E entity) {
        this.entity = entity;
    }

    // 载具与乘员

    public E getEntity() {
        return entity;
    }

    public VehicleContext<?>[] getNearbyVehicles(double radius) {
        if (entity.level().isClientSide() || !Double.isFinite(radius) || radius <= 0) {
            return new VehicleContext<?>[0];
        }
        double radiusSqr = radius * radius;
        var vehicles = entity.level().getEntitiesOfClass(AbstractVehicle.class, entity.getBoundingBox().inflate(radius),
                other -> other != entity && other.isAlive() && !other.isDestroyed() && entity.distanceToSqr(other) <= radiusSqr);
        return vehicles.stream().map(AbstractVehicle::createScriptContext).toArray(VehicleContext<?>[]::new);
    }

    public ControlUnit getControlUnit() {
        return entity.getDriverControlUnit();
    }

    public ControlUnit getControlUnit(String partId) {
        if (partId == null) {
            return null;
        }
        return entity.getPartUnit(partId).filter(PartUnit::isSeat).map(part -> part.controlUnit).orElse(null);
    }

    /**
     * 自载具实体创建以来经过的游戏刻数
     */
    public int tickCount() {
        return entity.tickCount;
    }

    public double getStructureLength() {
        return entity.getStructureLength();
    }

    /**
     * 当前质量包含燃料
     */
    public float getMass() {
        return entity.physicsEngine.physicsInfo.mass;
    }

    /**
     * 返回座位总数，包含已占用的座位
     */
    public int passengerCapacity() {
        return entity.passengerCapacity();
    }

    public boolean hasDriver() {
        return entity.getDriver() != null;
    }

    /**
     * 服务端向驾驶员的快捷栏上方发送纯文本提示。未发送时返回 {@code false}
     */
    public boolean sendActionBar(String message) {
        return sendActionBarTo(entity.getDriver(), message);
    }

    /**
     * 服务端向指定部件的操作者发送快捷栏提示。部件不存在或操作者不是玩家时返回 {@code false}
     */
    public boolean sendActionBar(String partId, String message) {
        return partId != null && sendActionBarTo(entity.getPartUnit(partId).map(PartUnit::getOwner).orElse(null), message);
    }

    private static boolean sendActionBarTo(Entity recipient, String message) {
        if (!(recipient instanceof ServerPlayer player) || message == null) {
            return false;
        }
        player.displayClientMessage(Component.literal(message), true);
        return true;
    }

    public boolean isDestroyed() {
        return entity.isDestroyed();
    }

    /**
     * 使载具进入损毁状态并重置损毁计时。实体仍留在世界中
     */
    public void setDestroyed() {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setDestroyed();
    }

    // 位置、运动与姿态

    public ScriptVec3 getPosition() {
        return ScriptVec3.of(entity.position());
    }

    public double getX() {
        return entity.getX();
    }

    public double getY() {
        return entity.getY();
    }

    public double getZ() {
        return entity.getZ();
    }

    public ScriptVec3 getDeltaMovement() {
        return ScriptVec3.of(entity.getDeltaMovement());
    }

    /**
     * 三维速度的大小，包含竖直分量，倒车时也为正值
     */
    public double getSpeed() {
        return entity.getDeltaMovement().length();
    }

    /**
     * 沿车体上方的过载倍数，接地时为 1
     */
    public float getOverload() {
        return entity.getOverload();
    }

    public boolean isOnGround() {
        return entity.onGround();
    }

    public float getXRot() {
        return entity.getXRot();
    }

    public void setXRot(float rot) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setXRot(rot);
    }

    public float getYRot() {
        return entity.getYRot();
    }

    public void setYRot(float rot) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setYRot(rot);
    }

    public float getZRot() {
        return entity.getZRot();
    }

    public void setZRot(float rot) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setZRot(rot);
    }

    /**
     * 按当前插值进度读取车身俯仰角。读取本刻角度用 {@link #getXRot()}
     */
    public float getViewXRot() {
        return entity.getViewXRot(getPartialTick());
    }

    /**
     * 按当前插值进度读取车身偏航角，跨越 ±180° 时沿短弧插值
     */
    public float getViewYRot() {
        return entity.getViewYRot(getPartialTick());
    }

    /**
     * 按当前插值进度读取车身侧倾角。读取本刻角度用 {@link #getZRot()}
     */
    public float getViewZRot() {
        return entity.getViewZRot(getPartialTick());
    }

    public boolean isViewZoomed() {
        return entity.isViewZoomed();
    }

    public void toggleViewZoom() {
        entity.toggleViewZoom();
    }

    // 能源、发动机与挡位

    public float getEnergy() {
        return entity.getEnergy();
    }

    public float getEnergyCapacity() {
        return entity.energyInfo.energyCapacity;
    }

    public void setEnergy(float amount) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setEnergy(amount);
    }

    /**
     * 返回超出容量、未能加入的量。全部加入时返回 0，客户端调用时原样返回 {@code amount}
     */
    public float addEnergy(float amount) {
        if (entity.level().isClientSide()) {
            return amount;
        }
        return entity.addEnergy(amount);
    }

    /**
     * 动力值大于 20 时返回 {@code true}，发动机开关状态见 {@link #isEngineOn()}
     */
    public boolean hasPower() {
        return entity.hasPower();
    }

    public float getPower() {
        return entity.getPower();
    }

    public void setPower(float power) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setPower(power);
    }

    public boolean isEngineOn() {
        return entity.isEngineOn();
    }

    public void toggleEngine() {
        toggleEngine(null);
    }

    /**
     * 传入 {@code true} 启动，{@code false} 关闭，{@code null} 等同于无参调用
     */
    public void toggleEngine(Boolean on) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.toggleEngine(on);
    }

    public float getEngineSpeed() {
        return entity.getEngineSpeed();
    }

    public void setEngineSpeed(float engineSpeed) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setEngineSpeed(engineSpeed);
    }

    public boolean hasConfiguredGears() {
        return entity.hasConfiguredGears();
    }

    /**
     * 自动换挡时，正数表示前进挡，负数表示倒挡，0 表示空挡
     */
    public int getGear() {
        return entity.getGear();
    }

    public void setGear(int gear) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setGear(gear);
    }

    /**
     * 按配置升一挡或降一挡，{@code up} 为真时升挡。未配置挡位时无效
     */
    public void shiftGear(boolean up) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.shiftGear(up);
    }

    // 部件与悬挂

    /**
     * 判断指定部件是否有操作者。部件不存在时返回 {@code false}
     */
    public boolean hasOwner(String id) {
        return entity.getPartUnit(id).map(part -> part.getOwner() != null).orElse(false);
    }

    /**
     * 部件当前的血量
     */
    public float getPartHealth(String id) {
        return entity.getPartUnit(id).map(PartUnit::getHealth).orElse(-1f);
    }

    /**
     * 部件的最大血量
     */
    public float getPartMaxHealth(String id) {
        return entity.getPartUnit(id).map(PartUnit::getMaxHealth).orElse(-1f);
    }

    public boolean isPartDestroyed(String id) {
        return entity.getPartUnit(id).map(PartUnit::isDestroyed).orElse(false);
    }

    public boolean isPartDetached(String id) {
        return entity.getPartUnit(id).map(PartUnit::isDetached).orElse(false);
    }

    public boolean isPartOn(String id) {
        return entity.getPartUnit(id).map(part -> {
            if (part instanceof SwitchableUnit<?> switchableUnit) {
                return switchableUnit.isOn();
            }
            return false;
        }).orElse(false);
    }

    public void setPartOn(String id, boolean on) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.getPartUnit(id).ifPresent(part -> {
            if (part instanceof SwitchableUnit<?> switchableUnit && switchableUnit.isOn() != on) {
                switchableUnit.setOn(on);
            }
        });
    }

    public boolean hasSuspension() {
        return entity.hasSuspension();
    }

    /**
     * 悬挂结构组沿局部 Y 轴的插值偏移量。找不到悬挂或结构组时返回 0
     */
    public double getSuspensionOffset(String id) {
        if (!(entity.getPartUnit(id).orElse(null) instanceof SuspensionUnit<?> suspension)) {
            return 0;
        }
        var group = suspension.getStructureGroup();
        return group == null ? 0 : Mth.lerp(getPartialTick(), group.offsetO.y, group.offset.y);
    }

    /**
     * 部件当前的局部俯仰角。部件不存在或不可转动时返回 0
     */
    public float getPartXRot(String id) {
        return entity.getPartUnit(id).map(part -> {
            if (part instanceof RotatableUnit<?> rotatable) {
                return rotatable.getViewXRot(getPartialTick());
            }
            return 0f;
        }).orElse(0f);
    }

    /**
     * 部件当前的局部偏航角。部件不存在或不可转动时返回 0
     */
    public float getPartYRot(String id) {
        return entity.getPartUnit(id).map(part -> {
            if (part instanceof RotatableUnit<?> rotatable) {
                return rotatable.getViewYRot(getPartialTick());
            }
            return 0f;
        }).orElse(0f);
    }

    /**
     * 返回已扣除部件初始安装角的俯仰范围。部件不存在或不可转动时返回 {@code null}
     */
    public RotationRange getPartXRotRange(String id) {
        if (entity.getPartUnit(id).orElse(null) instanceof RotatableUnit<?> part) {
            return new RotationRange(part.getXRotMin() - part.xSelfRot, part.getXRotMax() - part.xSelfRot, part.getXRotSpeed());
        }
        return null;
    }

    /**
     * 设置目标俯仰角。部件按自身转速逐刻接近目标，实际角度受 {@link #getPartXRotRange} 限制
     */
    public void setPartXAimRot(String id, float degrees) {
        if (!entity.level().isClientSide() && Float.isFinite(degrees)
                && entity.getPartUnit(id).orElse(null) instanceof RotatableUnit<?> part) {
            part.setXAimRot(degrees);
        }
    }

    /**
     * 将相对部件枢轴的局部偏移转换为世界坐标，计入部件、父级和车身的旋转。
     * 传入 {@code (0, 0, 0)} 可取枢轴位置。部件或结构组不存在时返回 {@code null}。
     */
    public ScriptVec3 getPartWorldPosition(String id, double x, double y, double z) {
        PartUnit<?> part = entity.getPartUnit(id).orElse(null);
        if (part == null || part.getStructureGroup() == null) {
            return null;
        }
        Vec3 point = part.getStructureGroup().pivotOffset.add(x, y, z);
        return ScriptVec3.of(part.worldPositionWithSelfRot(point, getPartialTick()));
    }

    // 碰撞查询与冲量

    /**
     * 按部件内的索引取得碰撞盒快照。部件不存在、索引越界或位置尚未初始化时返回 {@code null}
     */
    public ScriptBox getPartBox(String id, int index) {
        PartUnit<?> part = entity.getPartUnit(id).orElse(null);
        if (part == null || index < 0 || index >= part.getPartCubeOBBs().size()) {
            return null;
        }
        var cube = part.getPartCubeOBBs().get(index);
        if (cube.position == null) {
            return null;
        }
        return new ScriptBox(cube.position, new OBB(new Vector3f(), new Vector3f(cube.obb().extents()), new Quaternionf(cube.rotation)));
    }

    /**
     * 取穿透最深的方块碰撞体，返回从盒子指向该碰撞体的最小平移向量。
     * 长度为穿透深度。要将盒子移出该碰撞体，沿反方向移动。无重叠时返回零向量。
     */
    public ScriptVec3 getBlockMTV(ScriptBox box) {
        Vec3 center = box.center;
        var bounds = OBB.toAABB(List.of(box.local)).move(center);
        Vector3f deepest = new Vector3f();
        for (var shape : entity.level().getBlockCollisions(entity, bounds)) {
            for (var block : shape.toAabbs()) {
                Vector3f mtv = box.local.calculateMTV(block.move(-center.x, -center.y, -center.z));
                if (mtv.lengthSquared() > deepest.lengthSquared()) {
                    deepest = mtv;
                }
            }
        }
        return ScriptVec3.of(new Vec3(deepest));
    }

    /**
     * 服务端只返回与碰撞盒重叠最深的载具接触。未命中、禁用碰撞或在客户端调用时返回 {@code null}
     */
    public VehicleContact getVehicleContact(ScriptBox box) {
        if (entity.level().isClientSide() || !entity.collision || entity.noPhysics || !(getMass() > 0)) {
            return null;
        }
        var bounds = OBB.toAABB(List.of(box.local)).move(box.center);
        AbstractVehicle target = null;
        Vector3f deepest = new Vector3f();
        for (var other : entity.level().getEntitiesOfClass(AbstractVehicle.class, bounds,
                v -> v != entity && v.collision && !v.noPhysics && v.isPushable() && !entity.isPassengerOfSameVehicle(v))) {
            var body = other.getMainCubeOBB();
            if (body == null || body.position == null || !(other.physicsEngine.physicsInfo.mass > 0)) {
                continue;
            }
            var overlap = vehicleOverlap(box, body);
            if (overlap.lengthSquared() > deepest.lengthSquared()) {
                target = other;
                deepest = overlap;
            }
        }
        return target == null ? null : new VehicleContact(entity, target, box, deepest);
    }

    /**
     * 在服务端查询包围盒包含该世界坐标点的非载具实体。未命中时返回 {@code null}。
     * 可用 {@link EntityContact#next()} 遍历其余命中。
     */
    public EntityContact getEntityContact(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return null;
        }
        var bounds = new AABB(x, y, z, x, y, z).inflate(1.0e-6);
        return entityContacts(bounds, aabb -> aabb.contains(x, y, z));
    }

    /**
     * 在服务端查询与旋转后的碰撞盒相交的非载具实体，避免点采样遗漏边角。
     * 未命中时返回 {@code null}，多个命中用 {@link EntityContact#next()} 遍历。
     */
    public EntityContact getEntityContact(ScriptBox box) {
        var center = box.center;
        var bounds = OBB.toAABB(List.of(box.local)).move(center);
        return entityContacts(bounds, aabb -> OBB.isColliding(box.local, aabb.move(-center.x, -center.y, -center.z)));
    }

    /**
     * 计算世界坐标点 {@code point} 沿给定方向的碰撞响应。方向会自动归一化。
     * {@code speed()} 包含车体转动产生的速度，{@code inverseEffectiveMass()} 为该方向的有效质量倒数。
     */
    public PhysicsEngine.ImpactAxis getImpactAxis(ScriptVec3 point, ScriptVec3 direction) {
        return entity.physicsEngine.impactAxis(vector(point), vector(direction).normalize());
    }

    /**
     * 在世界坐标点施加冲量。冲量向量用世界坐标表示，单位为质量 × 格/刻
     */
    public void applyImpulse(ScriptVec3 point, ScriptVec3 impulse) {
        Vec3 position = vector(point);
        if (!entity.level().isClientSide() && Double.isFinite(position.lengthSqr())) {
            entity.physicsEngine.applyImpulse(position, vector(impulse));
        }
    }

    // 容器与装载

    public int getContainerSize() {
        return entity.getContainerSize();
    }

    /**
     * 非空槽位数占总槽位数的比例。一个槽位只放一件物品也算占用，容器没有槽位时返回 0
     */
    public double getContainerFillRate() {
        return entity.getContainerFillRate();
    }

    /**
     * 读取脚本通过 {@link #setContainerLoad} 设置的装载量，与槽位占用率相互独立
     */
    public float getContainerLoad() {
        return entity.getContainerLoad();
    }

    /**
     * 将装载量限制在 0 到 1 之间并同步给客户端。不会改动物品或载具质量
     */
    public void setContainerLoad(float load) {
        entity.setContainerLoad(load);
    }

    /**
     * 返回物品注册名。槽位为空或越界时返回空字符串
     */
    public String getContainerItemId(int slot) {
        ItemStack stack = entity.getItem(slot);
        return stack.isEmpty() ? "" : ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
    }

    public int getContainerItemCount(int slot) {
        return entity.getItem(slot).getCount();
    }

    /**
     * 返回槽位中方块物品对应的方块注册名。空槽、非方块物品返回空字符串。
     * 带 NBT 的物品无法用默认方块状态还原，也返回空字符串。
     */
    public String getContainerBlockId(int slot) {
        ItemStack stack = entity.getItem(slot);
        if (stack.isEmpty() || stack.hasTag() || !(stack.getItem() instanceof BlockItem item)) {
            return "";
        }
        return ForgeRegistries.BLOCKS.getKey(item.getBlock()).toString();
    }

    /**
     * 向指定槽位放入最多 {@code count} 件物品。返回实际插入的数量，受堆叠上限和槽位限制
     */
    public int insertContainerItem(int slot, String itemId, int count) {
        ResourceLocation id = itemId == null ? null : ResourceLocation.tryParse(itemId);
        if (entity.level().isClientSide() || slot < 0 || slot >= getContainerSize() || count <= 0 || id == null) {
            return 0;
        }
        var item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == Items.AIR) {
            return 0;
        }
        var stack = new ItemStack(item, count);
        return count - new InvWrapper(entity).insertItem(slot, stack, false).getCount();
    }

    /**
     * 从指定槽位移除最多 {@code count} 件物品，返回实际移除的数量。不会生成掉落物
     */
    public int removeContainerItem(int slot, int count) {
        if (entity.level().isClientSide() || count <= 0) {
            return 0;
        }
        ItemStack taken = entity.removeItem(slot, count);
        if (!taken.isEmpty()) entity.setChanged();
        return taken.getCount();
    }

    /**
     * 在指定世界坐标生成掉落物，成功后才从槽位扣除。返回实际扣除的数量，失败时返回 0
     */
    public int dropContainerItem(int slot, int count, double x, double y, double z) {
        ItemStack stack = entity.getItem(slot);
        if (stack.isEmpty() || count <= 0 || loadedBlockPos(x, y, z) == null) {
            return 0;
        }
        int amount = Math.min(count, stack.getCount());
        ItemEntity drop = new ItemEntity(entity.level(), x, y, z, stack.copyWithCount(amount));
        drop.setDefaultPickUpDelay();
        return entity.level().addFreshEntity(drop) ? removeContainerItem(slot, amount) : 0;
    }

    /**
     * 按槽位顺序向客户端同步最多 {@code limit} 组匹配 {@code itemId} 的物品，供动画脚本调用 {@code renderItem}。
     * 渲染索引从 0 连续编号。传入 0 作为上限会清空之前同步的列表。
     */
    public void syncContainerItems(String itemId, int limit) {
        if (entity.level().isClientSide()) {
            return;
        }
        ResourceLocation id = itemId == null ? null : ResourceLocation.tryParse(itemId);
        CompoundTag data = new CompoundTag();
        ListTag items = new ListTag();
        for (int slot = 0; slot < getContainerSize() && items.size() < limit; slot++) {
            ItemStack stack = entity.getItem(slot);
            if (!stack.isEmpty() && id != null && id.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))) {
                items.add(stack.save(new CompoundTag()).copy());
            }
        }
        if (!items.isEmpty()) {
            data.put("Items", items);
        }
        entity.getEntityData().set(AbstractVehicle.ITEMS, data);
    }

    // 方块查询与作业

    /**
     * 返回方块注册名。客户端、越界或区块未加载时返回空字符串，可据此与空气区分
     */
    public String getBlockId(double x, double y, double z) {
        BlockPos pos = loadedBlockPos(x, y, z);
        if (pos == null) {
            return "";
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(entity.level().getBlockState(pos).getBlock());
        return id == null ? "" : id.toString();
    }

    /**
     * 按注册名检查方块标签，{@code tagId} 写作 {@code minecraft:logs}，省略开头的 {@code #}
     */
    public boolean isBlockInTag(String blockId, String tagId) {
        ResourceLocation id = blockId == null ? null : ResourceLocation.tryParse(blockId);
        ResourceLocation tag = tagId == null ? null : ResourceLocation.tryParse(tagId);
        if (id == null || tag == null || !ForgeRegistries.BLOCKS.containsKey(id)) {
            return false;
        }
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        return block != null && block.defaultBlockState().is(TagKey.create(Registries.BLOCK, tag));
    }

    /**
     * 判断方块的上表面能否提供支撑。位置不可访问时返回 {@code false}
     */
    public boolean hasSolidTop(double x, double y, double z) {
        BlockPos pos = loadedBlockPos(x, y, z);
        return pos != null && entity.level().getBlockState(pos).isFaceSturdy(entity.level(), pos, Direction.UP);
    }

    /**
     * 空气、纯流体、不可破坏的方块或不可访问的位置均返回负值
     */
    public float getBlockHardness(double x, double y, double z) {
        BlockPos pos = loadedBlockPos(x, y, z);
        return pos == null ? -1 : blockHardness(pos, entity.level().getBlockState(pos));
    }

    /**
     * 在服务端破坏方块。{@code drop} 控制是否生成掉落物，返回值表示方块是否被破坏
     */
    public boolean destroyBlock(double x, double y, double z, boolean drop) {
        return breakBlock(x, y, z, drop, -1, 0);
    }

    /**
     * 破坏方块后，尝试将最多 {@code limit} 件无 NBT 的方块物品放入指定槽位，其余在原地掉落。
     * 返回值表示破坏是否成功，即使没有物品入库也可能返回 {@code true}。
     */
    public boolean destroyBlockToContainer(double x, double y, double z, int slot, int limit) {
        return breakBlock(x, y, z, true, slot, limit);
    }

    /**
     * 用方块的默认状态放置到可替换的位置。成功时播放放置音效并返回 {@code true}，容器里的物品需由脚本另行扣除
     */
    public boolean placeBlock(double x, double y, double z, String blockId) {
        BlockPos pos = loadedBlockPos(x, y, z);
        ResourceLocation id = blockId == null ? null : ResourceLocation.tryParse(blockId);
        if (pos == null || id == null || !canEditBlock(pos)) {
            return false;
        }
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        var level = entity.level();
        if (block == null || !level.getBlockState(pos).canBeReplaced()) {
            return false;
        }
        BlockState state = block.defaultBlockState();
        if (state.isAir() || !state.canSurvive(level, pos) || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
            return false;
        }
        if (!setBlock(pos, state)) {
            return false;
        }
        var sound = state.getSoundType(level, pos, entity);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        return true;
    }

    /**
     * 只收获已成熟的作物。成功后产生正常掉落物，原位置不会自动补种
     */
    public boolean harvestCrop(double x, double y, double z) {
        BlockPos pos = loadedBlockPos(x, y, z);
        if (pos == null) {
            return false;
        }
        BlockState state = entity.level().getBlockState(pos);
        return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state) && destroyBlock(x, y, z, true);
    }

    /**
     * 将上方为空气的草方块、泥土或土径耕成耕地，成功时返回 {@code true}
     */
    public boolean tillBlock(double x, double y, double z) {
        BlockPos pos = loadedBlockPos(x, y, z);
        if (pos == null || !AllConfigs.common.canDestroyBlock.get() || !canEditBlock(pos)) {
            return false;
        }
        var level = entity.level();
        BlockState state = level.getBlockState(pos);
        if (!(state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.DIRT_PATH))
                || !level.isEmptyBlock(pos.above())) {
            return false;
        }
        return setBlock(pos, Blocks.FARMLAND.defaultBlockState());
    }

    // 灯光

    /**
     * 组内至少有一盏手动控制的灯且这些灯全部开启时返回 {@code true}
     */
    public boolean areAllLightsOn(String group) {
        return entity.areAllLightsOn(group);
    }

    /**
     * 控制指定组内的手动灯光。传入 {@code null} 时作用于所有组
     */
    public void setLightsOn(String group, boolean on) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setLightsOn(group, on);
    }

    /**
     * 按灯光部件 ID 设置颜色。RGB 各分量均须在 0 到 1 之间，任一越界则整次设置无效
     */
    public void setLightColor(String id, double red, double green, double blue) {
        if (entity.level().isClientSide() || !(red >= 0 && red <= 1 && green >= 0 && green <= 1 && blue >= 0 && blue <= 1)) {
            return;
        }
        entity.getPartUnit(id).ifPresent(part -> {
            if (part instanceof LightUnit light) {
                light.setColor(new Vec3(red, green, blue));
            }
        });
    }

    // 武器

    private AbstractVehicleWeapon<?> getWeapon(String id, int weaponIndex) {
        if (id == null || !(entity.getPartUnit(id).orElse(null) instanceof WeaponUnit unit)) {
            return null;
        }
        List<AbstractVehicleWeapon<?>> weapons = unit.getIndexedWeapons();
        if (weaponIndex < 0 || weaponIndex >= weapons.size()) {
            return null;
        }
        AbstractVehicleWeapon<?> weapon = weapons.get(weaponIndex);
        if (weapon instanceof VehicleWeaponAgent agent) {
            return agent.getWeaponUnit().getCurrentWeapon().orElse(null);
        }
        return weapon;
    }

    /**
     * 按武器部件 ID 和武器索引读取显示名。部件或索引无效时返回空字符串
     */
    public String getWeaponName(String id, int weaponIndex) {
        var weapon = getWeapon(id, weaponIndex);
        return weapon == null ? "" : weapon.getDisplayName().getString();
    }

    /**
     * 部件或武器索引无效时返回 0，与弹药耗尽时相同
     */
    public int getWeaponRemainAmmo(String id, int weaponIndex) {
        var weapon = getWeapon(id, weaponIndex);
        return weapon == null ? 0 : weapon.getRemainAmmo();
    }

    /**
     * 当前主武器在指定距离（格）归零所需的仰角（度），不支持归零时返回 0
     */
    public double getWeaponZeroingAngle(String id, double distance) {
        if (id == null || !(entity.getPartUnit(id).orElse(null) instanceof WeaponUnit unit)) {
            return 0;
        }
        var weapon = unit.getCurrentWeapon().orElse(null);
        return weapon == null ? 0 : weapon.getZeroingAngle(distance);
    }

    public double getWeaponZeroingAngle(String id, int weaponIndex, double distance) {
        var weapon = getWeapon(id, weaponIndex);
        return weapon == null ? 0 : weapon.getZeroingAngle(distance);
    }

    // 粒子

    /**
     * 服务端向附近玩家发送一批粒子，返回接收玩家数。世界坐标以格为单位，每次最多 256 个。
     * spreadX/Y/Z 是各轴位置的标准差，speed 是各轴随机初速度的标准差（格/刻）。
     * 粒子大小等专属参数由 ParticleUtil 构造，具体运动由对应粒子实现决定。
     */
    public int sendParticles(ParticleOptionsWrapper particle, double x, double y, double z, int count,
                             float spreadX, float spreadY, float spreadZ, float speed) {
        if (count <= 0 || spreadX < 0 || spreadY < 0 || spreadZ < 0 || speed < 0) {
            return 0;
        }
        return emitParticles(particle, x, y, z, Math.min(count, 256), spreadX, spreadY, spreadZ, speed);
    }

    /**
     * 服务端在指定世界坐标发送单个粒子，提供定向初速度（格/刻），返回接收玩家数
     */
    public int sendParticle(ParticleOptionsWrapper particle, double x, double y, double z, float vx, float vy, float vz) {
        // 原版协议中 count = 0 表示只生成一个粒子，初速度为三个偏移量乘以 speed
        return emitParticles(particle, x, y, z, 0, vx, vy, vz, 1);
    }

    private int emitParticles(ParticleOptionsWrapper particle, double x, double y, double z, int count,
                              float dx, float dy, float dz, float speed) {
        if (!(entity.level() instanceof ServerLevel level) || particle == null
                || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(dx) || !Float.isFinite(dy) || !Float.isFinite(dz) || !Float.isFinite(speed)) {
            return 0;
        }
        return level.sendParticles(particle.options(), x, y, z, count, dx, dy, dz, speed);
    }

    // 音效

    /**
     * 在载具原点播放一次音效。服务端调用会广播给跟踪载具的玩家，客户端调用仅在本机播放
     */
    public void playSound(String soundId, float volume, float pitch) {
        playSound(soundId, volume, pitch, false);
    }

    /**
     * 循环播放时，可用 {@link #stopSound} 和同一声音 ID 停止播放
     */
    public void playSound(String soundId, float volume, float pitch, boolean loop) {
        playSound(soundId, volume, pitch, loop, 0, false, false);
    }

    /**
     * 播放一次音效，{@code fadeTicks} 指定淡入或淡出持续的游戏刻数
     */
    public void playSound(String soundId, float volume, float pitch, int fadeTicks, boolean fadeIn, boolean fadeOut) {
        playSound(soundId, volume, pitch, false, fadeTicks, fadeIn, fadeOut);
    }

    /**
     * {@code volume} 和 {@code pitch} 必须是有限正数。{@code fadeTicks} 以游戏刻为单位，负值按 0 处理。
     * {@code fadeIn} 和 {@code fadeOut} 分别控制淡入和淡出。
     */
    public void playSound(String soundId, float volume, float pitch, boolean loop, int fadeTicks, boolean fadeIn, boolean fadeOut) {
        if (!Float.isFinite(volume) || volume <= 0 || !Float.isFinite(pitch) || pitch <= 0) {
            return;
        }
        SoundEvent sound = SoundUtil.resolveSound(soundId);
        if (sound == null) {
            return;
        }
        entity.playVehicleSound(sound, Vec3.ZERO, volume, 1f, pitch, loop, Math.max(0, fadeTicks), fadeIn, fadeOut, true);
    }

    public void stopSound(String soundId) {
        SoundEvent sound = SoundUtil.resolveSound(soundId);
        if (sound == null) {
            return;
        }
        entity.playVehicleSound(sound, false);
    }

    // 脚本返回类型

    /**
     * 部件俯仰角的上下限以度为单位，{@code speed()} 为每刻可转动的度数
     */
    public record RotationRange(float min, float max, float speed) {}

    /**
     * 世界坐标下的部件碰撞盒快照，中心保留双精度。平移和旋转均返回新盒子，不影响实际部件
     */
    public static final class ScriptBox {
        private final Vec3 center;
        private final OBB local;

        private ScriptBox(Vec3 center, OBB local) {
            this.center = center;
            this.local = local;
        }

        public ScriptVec3 center() {
            return ScriptVec3.of(center);
        }

        /**
         * 按世界坐标轴平移指定距离，三个参数均为相对位移
         */
        public ScriptBox move(double x, double y, double z) {
            return new ScriptBox(center.add(x, y, z), local);
        }

        /**
         * 绕经过世界坐标点 {@code pivot} 的轴 {@code axis} 旋转，正角度遵循右手定则
         */
        public ScriptBox rotateAround(ScriptVec3 pivot, ScriptVec3 axis, float degrees) {
            Vec3 origin = vector(pivot);
            Quaternionf q = new Quaternionf().rotationAxis(degrees * Mth.DEG_TO_RAD, vector(axis).toVector3f());
            Vec3 offset = new Vec3(q.transform(center.subtract(origin).toVector3f()));
            return new ScriptBox(origin.add(offset), new OBB(new Vector3f(), local.extents(), q.mul(local.rotation())));
        }
    }

    /**
     * 脚本碰撞盒与目标载具的接触。法线从盒子指向目标载具
     */
    public static final class VehicleContact {
        private final AbstractVehicle source, target;
        private final int tick;
        private final Vec3 point, normal;
        private final double depth;

        private VehicleContact(AbstractVehicle source, AbstractVehicle target, ScriptBox box, Vector3f overlap) {
            this.source = source;
            this.target = target;
            this.tick = source.tickCount;
            this.depth = overlap.length();
            this.normal = new Vec3(overlap).scale(1 / depth);
            var body = target.getMainCubeOBB();
            var relative = new OBB(body.position.subtract(box.center).toVector3f(), body.obb().extents(), body.rotation);
            this.point = box.center.add(new Vec3(OBB.getClosestPointOBB(new Vector3f(), relative)));
        }

        public int targetId() {
            return target.getId();
        }

        /**
         * 查询时的穿透深度，单位为格
         */
        public double depth() {
            return depth;
        }

        /**
         * 用另一个碰撞盒重新计算与同一目标的穿透深度。分离时返回 0
         */
        public double depthAt(ScriptBox box) {
            return vehicleOverlap(box, target.getMainCubeOBB()).length();
        }

        /**
         * 计算使双方沿法线以 {@code speed} 分离所需的冲量。结果小于或等于 0 时无需再推
         */
        public double impulseForSpeed(double speed) {
            var a = source.physicsEngine.impactAxis(point, normal);
            var b = target.physicsEngine.impactAxis(point, normal);
            return (speed + a.speed() - b.speed()) / (a.inverseEffectiveMass() + b.inverseEffectiveMass());
        }

        /**
         * 仅在查询当刻生效。沿法线推开目标，同时向本车施加反向冲量。忽略非正数和非有限值
         */
        public void applyImpulse(double impulse) {
            if (source.tickCount != tick || source.isRemoved() || target.isRemoved()
                    || !(impulse > 0) || !Double.isFinite(impulse)) {
                return;
            }
            target.physicsEngine.applyPairImpulse(source.physicsEngine, point, point, normal.scale(impulse));
        }
    }

    /**
     * 一次查询命中的非载具实体，可沿 {@link #next()} 遍历，直到返回 {@code null}
     */
    public static final class EntityContact {
        private final AbstractVehicle source;
        private final Entity target;
        private final int tick;

        private final EntityContact next;

        private EntityContact(AbstractVehicle source, Entity target, EntityContact next) {
            this.source = source;
            this.target = target;
            this.tick = source.tickCount;
            this.next = next;
        }

        public EntityContact next() {
            return next;
        }

        public int targetId() {
            return target.getId();
        }

        /**
         * 目标能否被准星选中
         */
        public boolean isPickable() {
            return target.isPickable();
        }

        /**
         * 仅在查询当刻造成载具碰撞伤害，伤害归属驾驶员。忽略同车乘员、本车承载的实体和驾驶员的宠物。
         * 返回目标是否接受此次伤害。
         */
        public boolean hurt(float amount) {
            if (!(amount > 0) || !Float.isFinite(amount) || source.tickCount != tick || source.isRemoved()
                    || !target.isAlive() || target.level() != source.level() || source.isPassengerOfSameVehicle(target)
                    || VehicleSupport.isSupportedBy(target, source)) {
                return false;
            }
            var driver = source.getDriver();
            if (driver != null && target instanceof TamableAnimal pet && pet.getOwner() == driver) {
                return false;
            }
            return target.hurt(AllDamageTypes.Sources.vehicleCollision(source.level().registryAccess(), source, driver, null), amount);
        }
    }

    // 内部实现

    private static Vec3 vector(ScriptVec3 v) {
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vector3f vehicleOverlap(ScriptBox box, VehicleCubeOBB body) {
        var inverse = new Quaternionf(body.rotation).conjugate();
        // 先用双精度求相对位置，再转到目标车的碰撞盒坐标系，避免远离原点时丢失精度
        var center = inverse.transform(box.center.subtract(body.position).toVector3f());
        var local = new OBB(center, box.local.extents(), inverse.mul(box.local.rotation()));
        var e = body.obb().extents();
        return body.rotation.transform(local.calculateMTV(new AABB(-e.x, -e.y, -e.z, e.x, e.y, e.z)));
    }

    private EntityContact entityContacts(AABB bounds, Predicate<AABB> intersects) {
        if (entity.level().isClientSide() || !entity.collision || entity.noPhysics) {
            return null;
        }
        var targets = entity.level().getEntities(entity, bounds, other -> !(other instanceof AbstractVehicle)
                && other.isAlive() && !other.isSpectator() && !entity.isPassengerOfSameVehicle(other)
                && intersects.test(other.getBoundingBox()));
        EntityContact first = null;
        for (int i = targets.size() - 1; i >= 0; --i) {
            first = new EntityContact(entity, targets.get(i), first);
        }
        return first;
    }

    private BlockPos loadedBlockPos(double x, double y, double z) {
        if (!(entity.level() instanceof ServerLevel level)
                || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return null;
        }
        // 脚本探测方块时不能触发区块加载
        BlockPos pos = BlockPos.containing(x, y, z);
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.hasChunkAt(pos) ? pos : null;
    }

    private float blockHardness(BlockPos pos, BlockState state) {
        return state.isAir() || state.liquid() ? -1 : state.getDestroySpeed(entity.level(), pos);
    }

    private boolean canEditBlock(BlockPos pos) {
        return !(getControlUnit().getOperator() instanceof Player player)
                || (player.mayBuild() && entity.level().mayInteract(player, pos));
    }

    private boolean breakBlock(double x, double y, double z, boolean drop, int slot, int limit) {
        BlockPos pos = loadedBlockPos(x, y, z);
        if (pos == null || !AllConfigs.common.canDestroyBlock.get() || !canEditBlock(pos)) {
            return false;
        }
        var level = entity.level();
        BlockState state = level.getBlockState(pos);
        if (blockHardness(pos, state) < 0 || !state.canEntityDestroy(level, pos, entity)) {
            return false;
        }
        if (getControlUnit().getOperator() instanceof Player player
                && MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player))) {
            return false;
        }
        if (slot < 0 || slot >= getContainerSize() || limit <= 0 || state.hasBlockEntity()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
            return level.destroyBlock(pos, drop, entity);
        }
        var drops = Block.getDrops(state, (ServerLevel) level, pos, null, entity, ItemStack.EMPTY);
        if (!level.destroyBlock(pos, false, entity)) {
            return false;
        }
        var inventory = new InvWrapper(entity);
        for (ItemStack stack : drops) {
            if (limit > 0 && stack.getItem() instanceof BlockItem && !stack.hasTag()) {
                int offered = Math.min(stack.getCount(), limit);
                int inserted = offered - inventory.insertItem(slot, stack.copyWithCount(offered), false).getCount();
                stack.shrink(inserted);
                limit -= inserted;
            }
            if (!stack.isEmpty()) Block.popResource(level, pos, stack);
        }
        state.spawnAfterBreak((ServerLevel) level, pos, ItemStack.EMPTY, false);
        return true;
    }

    private boolean setBlock(BlockPos pos, BlockState state) {
        var level = entity.level();
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        if (!level.setBlock(pos, state, Block.UPDATE_CLIENTS)) {
            return false;
        }
        var operator = getControlUnit().getOperator();
        if (ForgeEventFactory.onBlockPlace(operator == null ? entity : operator, snapshot, Direction.UP)) {
            snapshot.restore(true, true);
            return false;
        }
        level.updateNeighborsAt(pos, state.getBlock());
        return true;
    }

}

package org.ywzj.vehicle.vehicle.weapon;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.INBTSerializable;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.all.AllKeys;
import org.ywzj.vehicle.api.YwzjVehicleAPI;
import org.ywzj.vehicle.api.client.light.DynamicLight;
import org.ywzj.vehicle.api.custom.sync.SyncDataSerializers;
import org.ywzj.vehicle.api.event.VehicleFireEvent;
import org.ywzj.vehicle.audio.VehicleSound;
import org.ywzj.vehicle.audio.VehicleWeaponLoopSound;
import org.ywzj.vehicle.client.particle.MuzzleBlastParticle;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.AmmoDisplay;
import org.ywzj.vehicle.client.screen.CoordinateInputScreen;
import org.ywzj.vehicle.client.shader.light.DynamicLightManager;
import org.ywzj.vehicle.custom.part.data.WeaponUnitData;
import org.ywzj.vehicle.custom.sync.PartUnitSyncData;
import org.ywzj.vehicle.custom.sync.SyncDataHolder;
import org.ywzj.vehicle.custom.weapon.data.BaseVehicleWeaponData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.Channel;
import org.ywzj.vehicle.network.message.ClientVehicleAction;
import org.ywzj.vehicle.util.PhysicsHelper;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.AutoWeaponUnit;
import org.ywzj.vehicle.vehicle.part.WeaponBayUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.pojo.AimContext;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** 可配置的抽象武器模块<br/>
 * @param <T> 配置数据结构
 */
public abstract class AbstractVehicleWeapon<T extends BaseVehicleWeaponData> implements INBTSerializable<CompoundTag> {

    protected final AbstractVehicle vehicle;
    protected final WeaponUnit weaponUnit;
    private final int index;
    private final T data;
    private final String serializeId;
    private Component displayName;
    protected long lastShootTime = 0;
    protected int remainAmmo = 0;
    protected int reloadTime = 0;
    protected SyncDataHolder<Integer> remainAmmoHolder;
    protected SyncDataHolder<Integer> reloadTimeHolder;
    protected Vec3 targetLocation;
    private VehicleWeaponLoopSound fireLoopSound;
    protected final ThreadPoolExecutor soundsExecutor = new ThreadPoolExecutor(
            3,
            8,
            60,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(100),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.AbortPolicy()
    );

    /**
     *  你应该尽可能从工厂方法构建一个武器模块，而不是直接调用武器的构造方法<br/>
     *  此方法仅供子类实现使用<br/>
     *  参见{@link YwzjVehicleAPI#getVehicleWeaponManager()}
     */
    protected AbstractVehicleWeapon(AbstractVehicle vehicle, WeaponUnit weaponUnit, int index, T data, String serializeId) {
        this.vehicle = vehicle;
        this.weaponUnit = weaponUnit;
        this.index = index;
        this.data = data;
        this.displayName = Component.translatable(data.getName());
        this.serializeId = serializeId;
    }

    public void defineSyncData(PartUnitSyncData syncData) {
        this.remainAmmoHolder = syncData.define(SyncDataSerializers.INT, this::setRemainAmmo, this::getRemainAmmo, remainAmmo);
        this.reloadTimeHolder = syncData.define(SyncDataSerializers.INT, this::setReloadTime, this::getReloadTime, reloadTime);
    }

    public abstract boolean shoot(List<AimContext> aimContexts, LivingEntity shooter);

    protected boolean launch(Entity projectile, AimContext aim, int index) {
        if (!vehicle.level().addFreshEntity(projectile)) {
            return false;
        }
        boolean ripple = weaponUnit.getFiringMode() == WeaponUnitData.FiringMode.RIPPLE;
        if (data.getRecoilImpulse() > 0) {
            // 炮闩位置取自服务端，避免把炮口的车速补偿计入力臂
            var bolts = weaponUnit.getBolts();
            var bolt = ripple ? weaponUnit.getCurrentBolt() : bolts.get(index % bolts.size());
            Vec3 point = weaponUnit.worldBoltPosition(bolt);
            Vec3 direction = VectorUtil.rotToVec(aim.direction.x, aim.direction.y).normalize();
            Vec3 impulse = direction.scale(-data.getRecoilImpulse() / PhysicsHelper.TICKS_PER_SECOND);
            vehicle.physicsEngine.applyImpulse(point, impulse, data.getRecoilDuration() * PhysicsHelper.TICKS_PER_SECOND);
        }
        if (ripple) {
            weaponUnit.countFire(1);
        }
        return true;
    }

    public double getZeroingAngle(double distance) {
        return 0;
    }

    public boolean check(List<AimContext> aimContexts, LivingEntity shooter) {
        return true;
    }

    public void onSwitchTo() {}

    public void onSwitchFrom() {}

    public boolean shouldUnloadOnSwitch() {
        return getData().getReload().shouldUnloadOnSwitch();
    }

    public void setRemainAmmo(int remainAmmo) {
        this.remainAmmo = remainAmmo;
    }

    protected void setReloadTime(int reloadTime) {
        if (this.reloadTime > 0 && reloadTime == 0) {
            if (getReloadSound() != null) {
                Vec3 soundPosition = getWeaponUnit().worldPivotPosition();
                VehicleSound reloadSound = new VehicleSound(getReloadSound(), soundPosition.subtract(vehicle.position()),
                        1f, 2f, 1f,
                        false, 0, false, false, vehicle.getId());
                reloadSound.play();
            }
        }
        this.reloadTime = reloadTime;
    }

    public boolean isCoolingDown() {
        return System.currentTimeMillis() - lastShootTime < (this.getShootInterval() - (vehicle.level().isClientSide() ? 0 : 20));
    }

    public long getShootInterval() {
        return this.getData().getShootInterval();
    }

    @OnlyIn(Dist.CLIENT)
    public void openCoordinateInputScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null
                || weaponUnit.getFireControlSensorType() != WeaponUnitData.FireControlSensorType.LOC) {
            return;
        }
        Vec3 initialTarget = targetLocation != null ? targetLocation : currentAimHitPosition();
        minecraft.setScreen(new CoordinateInputScreen(initialTarget, position -> {
            if (weaponUnit.getFireControlSensorType() == WeaponUnitData.FireControlSensorType.LOC) {
                targetLocation = position;
            }
        }));
    }

    @OnlyIn(Dist.CLIENT)
    protected boolean preClientShoot() {
        Minecraft minecraft = Minecraft.getInstance();
        WeaponUnit parentWeaponUnit = weaponUnit.getParentWeaponUnit();
        if (parentWeaponUnit != null) {
            WeaponBayUnit weaponBayUnit = parentWeaponUnit.weaponBayUnits.get(this);
            if (weaponBayUnit != null && !weaponBayUnit.isFullyOn()) {
                if (!weaponBayUnit.isOn()) {
                    parentWeaponUnit.toggleCurrentWeaponBay();
                }
                return false;
            }
        }
        if (weaponUnit.getFireControlSensorType() == WeaponUnitData.FireControlSensorType.LOC && targetLocation == null) {
            if (minecraft.player != null) {
                Component tips = Component.translatable("tips.preset_coordinate_required", AllKeys.PRESET_COORDINATE_INPUT.getTranslatedKeyMessage());
                minecraft.player.displayClientMessage(tips, true);
            }
            return false;
        }
        return true;
    }

    @OnlyIn(Dist.CLIENT)
    public boolean doClientShoot() {
        if (!preClientShoot()) {
            return false;
        }
        if (MinecraftForge.EVENT_BUS.post(new VehicleFireEvent.Pre(vehicle, this, Minecraft.getInstance().player))) {
            return false;
        }
        if (isCoolingDown() || isReloading()) {
            return false;
        }
        if (!hasAmmo()) {
            return false;
        }
        int partUnitIndex;
        Optional<AbstractVehicleWeapon<?>> weaponOptional = weaponUnit.getCurrentWeapon();
        if (weaponOptional.isPresent() && weaponOptional.get() == this) {
            partUnitIndex = weaponUnit.getIndex();
        } else {
            partUnitIndex = weaponUnit.getParentWeaponUnit() != null ? weaponUnit.getParentWeaponUnit().getIndex() : weaponUnit.getIndex();
        }
        List<AimContext> aimContexts = getFiringAimContexts();
        if (aimContexts.isEmpty()) {
            return false;
        }
        Vec3 aimHitPosition = targetLocation != null ? targetLocation : currentAimHitPosition();
        aimContexts.forEach(aimContext -> {
            aimContext.from = aimContext.from.add(vehicle.getDeltaMovement());
            aimContext.position = aimHitPosition;
        });
        lastShootTime = System.currentTimeMillis();
        sendShoot(this.getVehicle(), partUnitIndex, getIndex(), aimContexts);
        refreshFireLoopSound();
        return true;
    }

    protected List<AimContext> getFiringAimContexts() {
        return switch (weaponUnit.getFiringMode()) {
            case RIPPLE -> Collections.singletonList(weaponUnit.aimContext());
            case SALVO, FULL_SALVO -> weaponUnit.aimContexts();
        };
    }

    @OnlyIn(Dist.CLIENT)
    protected Vec3 currentAimHitPosition() {
        WeaponUnit rootParentWeaponUnit = weaponUnit.getRootParentWeaponUnit();
        List<Vec3> positions = rootParentWeaponUnit.aimContexts().stream().map(context -> context.from).toList();
        double x = positions.stream().mapToDouble(pos -> pos.x).average().orElse(0);
        double y = positions.stream().mapToDouble(pos -> pos.y).average().orElse(0);
        double z = positions.stream().mapToDouble(pos -> pos.z).average().orElse(0);
        AimContext currentAimContext = rootParentWeaponUnit.aimContext();
        Vec3 targetVec = VectorUtil.rotToVec(currentAimContext.direction.x, currentAimContext.direction.y);
        Vec3 start = new Vec3(x, y, z);
        Vec3 end = start.add(targetVec.scale(LocalVehiclePlayer.renderDistance()));
        return VectorUtil.hitPosition(LocalVehiclePlayer.instance.getPlayer(), start, end);
    }

    @OnlyIn(Dist.CLIENT)
    public void refreshFireLoopSound() {
        SoundEvent sound = getFireLoopSound();
        var soundManager = Minecraft.getInstance().getSoundManager();
        if (sound == null) {
            if (fireLoopSound != null) {
                fireLoopSound.cancel();
                fireLoopSound = null;
            }
            return;
        }
        if (fireLoopSound == null || fireLoopSound.isStopped() || fireLoopSound.isFinishing() || !soundManager.isActive(fireLoopSound)
                || !fireLoopSound.getLocation().equals(sound.getLocation())) {
            if (fireLoopSound != null) {
                fireLoopSound.cancel();
            }
            fireLoopSound = new VehicleWeaponLoopSound(sound, this);
            fireLoopSound.play();
        } else {
            fireLoopSound.refresh();
        }
    }

    @OnlyIn(Dist.CLIENT)
    public void onClientFire() {
        playFireSounds();
        List<AimContext> aimContexts = getFiringAimContexts();
        if (aimContexts.isEmpty()) {
            return;
        }
        weaponUnit.countFire(aimContexts.size());
        float caliber = data.getCaliber();
        float scaleDivisor = 20f + 30f * caliber / 1000f;
        float scale = caliber / scaleDivisor;
        var display = ClientAssetsManager.INSTANCE.getWeaponDisplay(data.getWeaponId()).orElse(null);
        if (display != null && display.hasLight()) {
            Vec3 color = display.getLight().color();
            float strength = Mth.clamp(scale, 0.35f, 2.5f);
            for (AimContext aim : aimContexts) {
                DynamicLightManager.emit(DynamicLight.point(aim.from, color, 3 + strength * 2, 0.24f * strength), 2 + strength);
            }
        }
        spawnMuzzleParticles(aimContexts, scale);
    }

    @OnlyIn(Dist.CLIENT)
    protected void spawnMuzzleParticles(List<AimContext> aimContexts, float scale) {
        var random = vehicle.level().random;
        float blast = data.getMuzzleBlast();
        for (AimContext aim : aimContexts) {
            Vec3 direction = VectorUtil.rotToVec(aim.direction.x, aim.direction.y);
            for (int i = 0; i < 3 * blast + 1; i++) {
                double dx = (random.nextDouble() - 0.5) * 0.4 * blast;
                double dy = (random.nextDouble() - 0.5) * 0.2 * blast;
                double dz = (random.nextDouble() - 0.5) * 0.4 * blast;
                double speed = scale * (0.04 + random.nextDouble() * 0.05);
                MuzzleBlastParticle.spawn(aim.from.add(dx, dy, dz), direction.scale(speed), scale);
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    protected void playFireSounds() {
        Level level = vehicle.level();
        Vec3 soundPosition = getWeaponUnit().worldPivotPosition();
        if (getFireSound() != null) {
            level.playSound(LocalVehiclePlayer.instance.getPlayer(), soundPosition.x, soundPosition.y, soundPosition.z,
                    getFireSound(), SoundSource.PLAYERS,
                    4f, 1f);
            if (getShellSound() != null) {
                long interval;
                if (data.getMaxCapacity() == 1) {
                    interval = Math.min(2000, data.getReload().getTime() / 20 * 1000L / 2);
                } else {
                    interval = data.getShootInterval() / 20 * 1000 / 2;
                }
                long finalInterval = interval;
                soundsExecutor.submit(() -> {
                    try {
                        Thread.sleep(finalInterval);
                    } catch (Exception ignore) {}
                    Minecraft.getInstance().submit(() -> {
                        VehicleSound shellSound = new VehicleSound(getShellSound(), soundPosition.subtract(vehicle.position()),
                                1f, 2f, 1f,
                                false, 0, false, false, vehicle.getId());
                        shellSound.play();
                    });
                });
            }
        }
    }

    public int getReloadTime() {
        return reloadTime;
    }

    public int getRemainAmmo() {
        return remainAmmo;
    }

    public int getMaxCapacity() {
        return weaponUnit.getAmmoCapacity() != -1 ? weaponUnit.getAmmoCapacity() : this.getData().getMaxCapacity();
    }

    @OnlyIn(Dist.CLIENT)
    public static void sendShoot(AbstractVehicle abstractVehicle, int partUnitIndex, int weaponIndex, List<AimContext> aimContexts) {
        ClientVehicleAction action = new ClientVehicleAction();
        action.vehicleEntityId = abstractVehicle.getId();
        action.partUnitIndex = partUnitIndex;
        action.shoot = true;
        action.weaponIndex = weaponIndex;
        action.aimContexts = aimContexts;
        Channel.CHANNEL.sendToServer(action);
    }

    public boolean hasAmmo() {
        return remainAmmo > 0;
    }

    public boolean consumeAmmo(List<AimContext> aimContexts) {
        if (remainAmmo == 0) {
            return false;
        }
        if (remainAmmo >= aimContexts.size()) {
            remainAmmo -= aimContexts.size();
            return true;
        }
        aimContexts.subList(remainAmmo, aimContexts.size()).clear();
        remainAmmo = 0;
        return true;
    }

    /**
     * 获取载具储存中的弹药数量，此方法在客户端无效
     * @return 弹药数量
     */
    public int getStorageAmmo() {
        if (vehicle.level().isClientSide()) {
            return 0;
        }
        return vehicle.getCapability(ForgeCapabilities.ITEM_HANDLER).map(cap -> {
            int total = 0;
            for (int i = 0; i < cap.getSlots(); i++) {
                ItemStack stack = cap.getStackInSlot(i);
                if (isAmmoForWeapon(stack)) {
                    total += stack.getCount();
                }
            }
            return total;
        }).orElse(0);
    }

    /**
     * 获取载具储存中是否有可供该武器换弹的弹药，此方法在客户端无效
     * @return 是否有弹药
     */
    public boolean hasStorageAmmo() {
        if (vehicle.level().isClientSide()) {
            return false;
        }
        return vehicle.getCapability(ForgeCapabilities.ITEM_HANDLER).map(cap -> {
            for (int i = 0; i < cap.getSlots(); i++) {
                ItemStack stack = cap.getStackInSlot(i);
                if (stack.getItem() == AllItems.AMMO_CREATIVE.get()) {
                    return true;
                }
                if (isAmmoForWeapon(stack)) {
                    return true;
                }
            }
            return false;
        }).orElse(false);
    }

    public boolean isAmmoForWeapon(ItemStack stack) {
        return this.getData().getReload().isAmmo(stack);
    }

    public boolean canReload() {
        return hasStorageAmmo() && !isReloading() && (weaponUnit.getOwner() != null || weaponUnit instanceof AutoWeaponUnit);
    }

    public void startReload() {
        this.reloadTime = Math.max(0, this.getData().getReload().getTime());
        if (reloadTime == 0) {
            reload();
        }
    }

    public void tickReload() {
        if (reloadTime > 0) {
            reloadTime--;
            if (reloadTime == 0) {
                reload();
            }
        }
    }

    public void reload() {
        int maxCapacity = getMaxCapacity();
        if (vehicle.level().isClientSide() || remainAmmo >= maxCapacity) {
            return;
        }
        if (vehicle.getItemStacks().stream().anyMatch(stack -> stack.getItem() == AllItems.AMMO_CREATIVE.get())) {
            remainAmmo = maxCapacity;
        } else {
            reloadFromInventory(maxCapacity);
        }
    }

    protected void reloadFromInventory(int maxCapacity) {
        for (var item : vehicle.getItemStacks()) {
            int need = maxCapacity - remainAmmo;
            if (need <= 0) {
                break;
            }
            if (this.isAmmoForWeapon(item)) {
                int toTake = Math.min(need, item.getCount());
                item.shrink(toTake);
                remainAmmo += toTake;
            }
        }
    }

    public boolean isReloading() {
        return reloadTime > 0;
    }

    public void tick() {
        if (vehicle.level().isClientSide()) {
            return;
        }
        if (remainAmmo == 0) {
            if (isReloading()) {
                tickReload();
            } else if (canReload()) {
                startReload();
            }
        }
    }

    public boolean withSeeker() {
        return false;
    }

    public T getData() {
        return data;
    }

    public int getIndex() {
        return index;
    }

    public AbstractVehicle getVehicle() {
        return vehicle;
    }

    public WeaponUnit getWeaponUnit() {
        return weaponUnit;
    }

    public void setDisplayName(Component displayName) {
        this.displayName = displayName;
    }

    public Component getDisplayName() {
        return displayName;
    }

    public SoundEvent getFireSound() {
        Optional<AmmoDisplay> displayOptional = ClientAssetsManager.INSTANCE.getWeaponDisplay(data.getWeaponId());
        return displayOptional.map(display -> display.getSoundEvents().get("fire")).orElse(null);
    }

    public SoundEvent getFireLoopSound() {
        Optional<AmmoDisplay> displayOptional = ClientAssetsManager.INSTANCE.getWeaponDisplay(data.getWeaponId());
        return displayOptional.map(display -> display.getSoundEvents().get("fire_loop")).orElse(null);
    }

    public SoundEvent getShellSound() {
        Optional<AmmoDisplay> displayOptional = ClientAssetsManager.INSTANCE.getWeaponDisplay(data.getWeaponId());
        return displayOptional.map(display -> display.getSoundEvents().get("shell")).orElse(null);
    }

    public SoundEvent getReloadSound() {
        Optional<AmmoDisplay> displayOptional = ClientAssetsManager.INSTANCE.getWeaponDisplay(data.getWeaponId());
        return displayOptional.map(display -> display.getSoundEvents().get("reload")).orElse(null);
    }

    public boolean hasSyncData() {
        return true;
    }

    @Override
    public CompoundTag serializeNBT() {
        var tag = new CompoundTag();
        tag.putInt("RemainAmmo", remainAmmo);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        this.remainAmmo = nbt.getInt("RemainAmmo");
    }

    public String getSerializeId() {
        return serializeId;
    }

}

package org.ywzj.vehicle.entity.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Math;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.all.AllDamageTypes;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.all.AllSounds;
import org.ywzj.vehicle.api.entity.ICustomVehicle;
import org.ywzj.vehicle.api.entity.OBBEntity;
import org.ywzj.vehicle.api.entity.RemoteTickEntity;
import org.ywzj.vehicle.api.event.VehicleAttackEvent;
import org.ywzj.vehicle.api.event.VehicleMoveEvent;
import org.ywzj.vehicle.audio.SoundManager;
import org.ywzj.vehicle.audio.VehicleSound;
import org.ywzj.vehicle.capability.VehicleCapabilityProvider;
import org.ywzj.vehicle.client.particle.BulletHoleParticle;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.VehicleBedrockModel;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.custom.CommonAssetsManager;
import org.ywzj.vehicle.custom.part.data.PartUnitData;
import org.ywzj.vehicle.custom.part.data.PartUnitPojo;
import org.ywzj.vehicle.custom.vehicle.BaseVehicleData;
import org.ywzj.vehicle.custom.vehicle.VehicleScripts;
import org.ywzj.vehicle.entity.ContainerCraft;
import org.ywzj.vehicle.entity.misc.FakePlayer;
import org.ywzj.vehicle.item.VehicleItem;
import org.ywzj.vehicle.network.Channel;
import org.ywzj.vehicle.network.message.*;
import org.ywzj.vehicle.util.*;
import org.ywzj.vehicle.vehicle.DamageSystem;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.VehicleManager;
import org.ywzj.vehicle.vehicle.context.VehicleContext;
import org.ywzj.vehicle.vehicle.control.ControlUnit;
import org.ywzj.vehicle.vehicle.part.*;
import org.ywzj.vehicle.vehicle.passenger.SupportCollision;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;
import org.ywzj.vehicle.vehicle.passenger.WarningReceiver;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.pojo.AimContext;
import org.ywzj.vehicle.vehicle.pojo.DefenseStats;
import org.ywzj.vehicle.vehicle.pojo.EnergyInfo;
import org.ywzj.vehicle.vehicle.pojo.ViewInfo;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeGroup;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;
import org.ywzj.vehicle.vehicle.structure.VehicleStructOBBs;

import java.util.*;

public abstract class AbstractVehicle extends ContainerCraft implements RemoteTickEntity, OBBEntity, ICustomVehicle, IEntityAdditionalSpawnData {

    public static final EntityDataAccessor<Float> X_ROT = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> Y_ROT = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> Z_ROT = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> OVERLOAD = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> ENERGY = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> POWER = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Integer> GEAR = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> ENGINE_SPEED = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> ENGINE_ON = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> HORN_ON = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> DESTROYED = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<CompoundTag> ITEMS = SynchedEntityData.defineId(AbstractVehicle.class, EntityDataSerializers.COMPOUND_TAG);
    protected ResourceLocation vehicleId;
    protected ResourceLocation displayId;
    private BakedModelInstance vehicleModelInstance;
    private BakedModelInstance cabinModelInstance;
    private VehicleScripts vehicleScripts;
    private Component name;
    public final ControlUnit controlUnit;
    public List<Seat> seats;
    protected final List<PartUnit<?>> partUnits;
    protected Map<String, PartUnit<?>> partUnitMap;
    protected final List<SuspensionUnit<?>> suspensionUnits;
    protected final Map<String, DecorationUnit> decorationUnits;
    protected final HashSet<BulletHoleParticle> bulletHoleParticles;
    protected ViewInfo viewInfo;
    protected boolean viewZoomed;
    private final ZoomSmoother viewZoomSmoother = new ZoomSmoother(0);
    public EnergyInfo energyInfo;
    private final NavigableMap<Integer, Float> gearSpeeds = new TreeMap<>();
    public DefenseStats defenseStats;
    public Vec3 centerOffset;
    public float curbWeight;
    public Vec3 deltaMovementO = Vec3.ZERO;
    private double travelY;
    private float xRot;
    public float xRotO;
    private float lerpXRot;
    private float yRot;
    public float yRotO;
    private float lerpYRot;
    private float zRot;
    public float zRotO;
    private float lerpZRot;
    private int lerpRotSteps;
    protected List<VehicleCubeOBB> vehicleCubeOBBs;
    protected VehicleCubeOBB mainCubeOBB;
    protected double structureLength;
    public WarningReceiver warningReceiver;
    public PhysicsEngine physicsEngine;
    private final HashMap<LivingEntity, Vec3> dismountLocations;
    protected boolean driverXYRotControl = false;
    public boolean uav = false;
    protected boolean canWade;
    private Vec3 fakeOperatorPosition;
    private FakePlayer fakeOperator;
    public boolean collision = true;
    public boolean remote = false;
    public boolean renderBeyondRenderDistance = false;
    public Team remoteTeam;
    public boolean protectPassenger;
    protected boolean dataInitialized;
    protected int destroyedTick;
    protected int engineParticleTick;
    public final Map<String, VehicleCubeGroup> engineParticleGroups = new HashMap<>();
    private VehicleSound hornSoundInstance;
    public long lastRenderTime;

    protected AbstractVehicle(EntityType<? extends AbstractVehicle> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
        this.vehicleId = EntityType.getKey(pEntityType);
        this.seats = new ArrayList<>();
        this.controlUnit = new ControlUnit(this);
        this.partUnits = new ArrayList<>();
        this.partUnitMap = Map.of();
        this.suspensionUnits = new ArrayList<>();
        this.decorationUnits = new HashMap<>();
        this.bulletHoleParticles = new HashSet<>();
        this.vehicleCubeOBBs = new ArrayList<>();
        this.curbWeight = 1000;
        this.viewInfo = new ViewInfo();
        this.energyInfo = new EnergyInfo();
        this.setMaxUpStep(1.0f);
        this.physicsEngine = new PhysicsEngine(this);
        this.dismountLocations = new HashMap<>();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(X_ROT, 0f);
        this.entityData.define(Y_ROT, 0f);
        this.entityData.define(Z_ROT, 0f);
        this.entityData.define(OVERLOAD, 1f);
        this.entityData.define(ENERGY, 0f);
        this.entityData.define(POWER, 0f);
        this.entityData.define(GEAR, 0);
        this.entityData.define(ENGINE_SPEED, 0f);
        this.entityData.define(ENGINE_ON, false);
        this.entityData.define(HORN_ON, false);
        this.entityData.define(DESTROYED, false);
        this.entityData.define(ITEMS, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> dataValues) {
        super.onSyncedDataUpdated(dataValues);
        physicsEngine.physicsInfo.mass = curbWeight + entityData.get(ENERGY);
        if (dataValues.stream().anyMatch(value -> value.id() == X_ROT.getId() || value.id() == Y_ROT.getId() || value.id() == Z_ROT.getId())) {
            float targetXRot = entityData.get(X_ROT);
            float targetYRot = entityData.get(Y_ROT);
            float targetZRot = entityData.get(Z_ROT);
            if (targetXRot != lerpXRot || targetYRot != lerpYRot || targetZRot != lerpZRot) {
                this.lerpRotSteps = 3;
            }
            this.lerpXRot = targetXRot;
            this.lerpYRot = targetYRot;
            this.lerpZRot = targetZRot;
        }
    }

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putBoolean("Engine", isEngineOn());
        compound.putFloat("Power", getPower());
        compound.putInt("Gear", getGear());
        compound.putBoolean("Destroyed", isDestroyed());
        compound.putLong("DestroyedTick", destroyedTick);
        compound.putString(ICustomVehicle.TAG_VEHICLE_ID, this.getVehicleId().toString());
        compound.putString(ICustomVehicle.TAG_VEHICLE_DISPLAY_ID, this.getDisplayId().toString());
        compound.put("PartUnits", serializePartUnitsData());
        compound.put("DecorationUnits", serializeDecorationUnitsData());
        if (uav) {
            if (fakeOperatorPosition != null) {
                compound.putDouble("fakeOperatorPositionX", fakeOperatorPosition.x);
                compound.putDouble("fakeOperatorPositionY", fakeOperatorPosition.y);
                compound.putDouble("fakeOperatorPositionZ", fakeOperatorPosition.z);
            }
        }
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag compound) {
        if (compound.contains("Engine")) {
            toggleEngine(compound.getBoolean("Engine"));
        }
        if (compound.contains("Power")) {
            setPower(compound.getFloat("Power"));
        }
        if (compound.contains("Gear")) {
            setGear(compound.getInt("Gear"));
        }
        if (compound.contains("Destroyed", Tag.TAG_ANY_NUMERIC)) {
            entityData.set(DESTROYED, compound.getBoolean("Destroyed"));
        }
        if (compound.contains("DestroyedTick", Tag.TAG_ANY_NUMERIC)) {
            destroyedTick = compound.getInt("DestroyedTick");
        }
        if (compound.contains(ICustomVehicle.TAG_VEHICLE_ID, Tag.TAG_STRING)) {
            ResourceLocation vehicleId = ResourceLocation.tryParse(compound.getString(ICustomVehicle.TAG_VEHICLE_ID));
            if (vehicleId != null) {
                this.vehicleId = vehicleId;
            }
        }
        if (compound.contains(ICustomVehicle.TAG_VEHICLE_DISPLAY_ID, Tag.TAG_STRING)) {
            ResourceLocation displayId = ResourceLocation.tryParse(compound.getString(ICustomVehicle.TAG_VEHICLE_DISPLAY_ID));
            if (displayId != null) {
                this.displayId = displayId;
            }
        }
        this.initData();
        super.readAdditionalSaveData(compound);
        if (compound.contains("PartUnits", Tag.TAG_COMPOUND)) {
            deserializePartUnitsData(compound.getCompound("PartUnits"));
        }
        if (compound.contains("DecorationUnits", Tag.TAG_COMPOUND)) {
            deserializeDecorationUnitsData(compound.getCompound("DecorationUnits"));
        }
        if (uav) {
            if (compound.contains("fakeOperatorPositionX")) {
                fakeOperatorPosition = new Vec3(
                        compound.getDouble("fakeOperatorPositionX"),
                        compound.getDouble("fakeOperatorPositionY"),
                        compound.getDouble("fakeOperatorPositionZ")
                );
            }
        }
    }

    @NotNull
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(vehicleId);
        buffer.writeResourceLocation(getDisplayId());
        buffer.writeInt(destroyedTick);
        buffer.writeNbt(serializePartUnitsData());
        buffer.writeNbt(serializeDecorationUnitsData());
        buffer.writeInt(seats.size());
        for (Seat seat : seats) {
            buffer.writeInt(seat.passengerId);
        }
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        vehicleId = buffer.readResourceLocation();
        displayId = buffer.readResourceLocation();
        destroyedTick = buffer.readInt();
        initData();
        deserializePartUnitsData(buffer.readNbt());
        deserializeDecorationUnitsData(buffer.readNbt());
        initDisplayData();
        int[] passengerIdsBySeat = new int[buffer.readInt()];
        for (int index = 0; index < passengerIdsBySeat.length; index += 1) {
            passengerIdsBySeat[index] = buffer.readInt();
        }
        setSeats(passengerIdsBySeat);
    }

    public void writeData(CompoundTag data) {
        data.putString(ICustomVehicle.TAG_VEHICLE_ID, getVehicleId().toString());
        Entity driver = getDriver();
        if (driver != null) {
            data.putInt("driverId", driver.getId());
            Team team = driver.getTeam();
            if (team != null) {
                data.putString("teamName", team.getName());
            }
        }
        data.putBoolean("Destroyed", isDestroyed());
    }

    public void readData(CompoundTag data) {
        if (data.contains("driverId")) {
            controlUnit.setOperatorId(data.getInt("driverId"));
        }
        if (data.contains("teamName")) {
            remoteTeam = level().getScoreboard().getPlayerTeam(data.getString("teamName"));
        } else {
            remoteTeam = null;
        }
        if (data.contains("Destroyed")) {
            entityData.set(DESTROYED, data.getBoolean("Destroyed"));
        }
    }

    public void remoteTick() {}

    private CompoundTag serializePartUnitsData() {
        CompoundTag partUnitsTag = new CompoundTag();
        partUnits.forEach((partUnit -> {
            CompoundTag partTag = partUnit.serializeNBT();
            if (partTag.isEmpty()) {
                return;
            }
            partUnitsTag.put(partUnit.getId(), partTag);
        }));
        return partUnitsTag;
    }

    private void deserializePartUnitsData(CompoundTag partUnitsTag) {
        if (partUnitsTag != null) {
            partUnits.forEach(partUnit -> {
                if (partUnitsTag.contains(partUnit.getId(), Tag.TAG_COMPOUND)) {
                    CompoundTag partTag = partUnitsTag.getCompound(partUnit.getId());
                    partUnit.deserializeNBT(partTag);
                }
            });
        }
    }

    private CompoundTag serializeDecorationUnitsData() {
        CompoundTag decorationUnitsTag = new CompoundTag();
        decorationUnits.values().forEach((decorationUnit -> {
            CompoundTag partTag = decorationUnit.serializeNBT();
            if (partTag.isEmpty()) {
                return;
            }
            decorationUnitsTag.put(decorationUnit.getId(), partTag);
        }));
        return decorationUnitsTag;
    }

    private void deserializeDecorationUnitsData(CompoundTag decorationUnitsTag) {
        if (decorationUnitsTag == null) {
            return;
        }
        for (String id : decorationUnitsTag.getAllKeys()) {
            if (decorationUnitsTag.contains(id, Tag.TAG_COMPOUND)) {
                PartUnitPojo partUnitPojo = new PartUnitPojo();
                partUnitPojo.id = id;
                DecorationUnit decorationUnit = new DecorationUnit(id.hashCode(), this, new PartUnitData(partUnitPojo));
                CompoundTag partTag = decorationUnitsTag.getCompound(id);
                decorationUnit.deserializeNBT(partTag);
                decorationUnits.put(id, decorationUnit);
            }
        }
    }

    public CompoundTag serializeDistantRenderData() {
        CompoundTag data = new CompoundTag();
        data.putBoolean("Engine", isEngineOn());
        data.putFloat("Power", getPower());
        data.putFloat("EngineSpeed", getEngineSpeed());
        data.put("PartUnits", serializePartUnitsData());
        data.put("DecorationUnits", serializeDecorationUnitsData());
        return data;
    }

    public void deserializeDistantRenderData(CompoundTag data) {
        toggleEngine(data.getBoolean("Engine"));
        setPower(data.getFloat("Power"));
        setEngineSpeed(data.getFloat("EngineSpeed"));
        if (data.contains("PartUnits", Tag.TAG_COMPOUND)) {
            deserializePartUnitsData(data.getCompound("PartUnits"));
        }
        if (data.contains("DecorationUnits", Tag.TAG_COMPOUND)) {
            decorationUnits.clear();
            deserializeDecorationUnitsData(data.getCompound("DecorationUnits"));
        }
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        VehicleManager.add(this);
        if (!level().isClientSide()) {
            if (!dataInitialized) {
                initData();
            }
        }
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        VehicleManager.remove(this);
        partUnits.forEach((PartUnit::onRemoved));
        if (!level().isClientSide()) {
            if (uav) {
                if (getDriver() instanceof ServerPlayer serverPlayer && fakeOperator != null) {
                    onLeaveVehicle(serverPlayer);
                    serverPlayer.unRide();
                    Vec3 backPosition = fakeOperator.position();
                    serverPlayer.teleportTo(backPosition.x, backPosition.y, backPosition.z);
                    serverPlayer.setYRot(fakeOperator.getYRot());
                    serverPlayer.setYBodyRot(fakeOperator.yBodyRot);
                    serverPlayer.setXRot(fakeOperator.getXRot());
                    fakeOperatorPosition = null;
                }
            }
        }
    }

    public void initDisplayData() {
        ClientAssetsManager.INSTANCE.getVehicleDisplay(this.getDisplayId()).ifPresent(this::initDisplayData);
    }

    public void initData() {
        CommonAssetsManager.vehicleDataManager()
                .getVehicleData(this.getVehicleId())
                .ifPresentOrElse(this::initData,
                    () -> {
                        YwzjVehicle.LOGGER.error("No vehicle data found for {}", vehicleId);
                        this.discard();
                    }
                );
    }

    public void initDisplayData(VehicleDisplay<?, ?> display) {
        VehicleBedrockModel vehicleModel = display.getModel();
        if (vehicleModel != null && vehicleModel.hasBakedModel()) {
            vehicleModelInstance = vehicleModel.createBakedInstance();
        }
        if (display.getCabinDisplay() != null) {
            VehicleBedrockModel cabinModel = display.getCabinDisplay().getModel();
            if (cabinModel != null && cabinModel.hasBakedModel()) {
                cabinModelInstance = cabinModel.createBakedInstance();
            }
        }
    }

    private void initData(BaseVehicleData vehicleData) {
        initContainer(vehicleData.getContainerSize());
        if (getHealth() < 0) {
            setMaxHealth(vehicleData.getMaxHealth());
            setHealth(vehicleData.getMaxHealth());
        }
        this.name = vehicleData.getName();
        this.viewInfo = vehicleData.getViewInfo();
        this.energyInfo = vehicleData.getEnergyInfo();
        this.gearSpeeds.clear();
        for (EnergyInfo.Gear gear : this.energyInfo.gears) {
            if (gear != null && Float.isFinite(gear.maxSpeed) && gear.maxSpeed >= 0) {
                this.gearSpeeds.put(gear.gear, gear.maxSpeed);
            }
        }
        if (hasConfiguredGears()) {
            gearSpeeds.putIfAbsent(0, 0f);
        }
        this.physicsEngine.physicsInfo = vehicleData.getPhysicsInfo().copy();
        this.curbWeight = this.physicsEngine.physicsInfo.mass;
        this.physicsEngine.physicsInfo.mass = curbWeight + entityData.get(ENERGY);
        this.defenseStats = vehicleData.getDefenseStats();
        this.centerOffset = vehicleData.getCenterOffset();
        VehicleStructOBBs vehicleStruct = vehicleData.getVehicleStructObbs();
        this.vehicleCubeOBBs.addAll(vehicleStruct.obbs());
        this.mainCubeOBB = vehicleStruct.mainCubeOBB();
        this.structureLength = vehicleData.getStructureLength();
        BaseVehicleData.PartUnitsAndSeats partUnitsAndSeats = vehicleData.createPartUnits(this);
        this.partUnits.addAll(partUnitsAndSeats.partUnitMap().values());
        this.suspensionUnits.clear();
        for (PartUnit<?> partUnit : partUnits) {
            if (partUnit instanceof SuspensionUnit<?> suspension) {
                suspensionUnits.add(suspension);
            }
        }
        this.seats.addAll(partUnitsAndSeats.seats());
        this.uav = vehicleData.isUav();
        this.canWade = vehicleData.canWade();
        if (vehicleData.withWarningReceiver()) {
            this.warningReceiver = new WarningReceiver(this);
        }
        this.protectPassenger = vehicleData.isProtectPassenger();
        Map<String, PartUnit<?>> map = new HashMap<>();
        for (PartUnit<?> partUnit : partUnits) {
            map.put(partUnit.getId(), partUnit);
        }
        this.partUnitMap = map;
        vehicleData.inject(this);
        SuspensionUnit.calibrateRestLengths(this);
        updateOBBs();
        this.dataInitialized = true;
    }

    public VehicleContext<?> createScriptContext() {
        return new VehicleContext<>(this);
    }

    /**
     * 获取载具自定义配置ID，默认会是载具注册ID
     */
    @NotNull
    @Override
    public ResourceLocation getVehicleId() {
        return this.vehicleId;
    }

    @Override
    public void setVehicleId(@NotNull ResourceLocation vehicleId) {
        this.vehicleId = vehicleId;
    }

    @Override
    public ResourceLocation getDisplayId() {
        if (this.displayId == null) {
            return this.vehicleId;
        }
        return this.displayId;
    }

    @Override
    public void setDisplayId(ResourceLocation displayId) {
        this.displayId = displayId;
        if (!level().isClientSide()) {
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> this), new ServerVehicleChangeDisplay(this.getId(), displayId));
        }
    }

    @Override
    public Component getDisplayName() {
        return name;
    }

    @Override
    public void tick() {
        super.tick();
        deltaMovementO = getDeltaMovement();
        travelY = 0;
        tickPosAndRot();
        if (!this.isRemoved()) {
            aiStep();
        }
        if (level().isClientSide()) {
            tickSound();
            tickParticle();
            if (warningReceiver != null) {
                warningReceiver.tick();
            }
            if (isDestroyed()) {
                destroyedTick += 1;
            }
        } else {
            tickState();
            tickScripts();
            tickEnergy();
            tickPower();
            tickEngineSpeed();
            tickGear();
            tickPhysics(tickMove());
            tickOverload();
            if (MinecraftForge.EVENT_BUS.post(new VehicleMoveEvent(this))) {
                this.setDeltaMovement(Vec3.ZERO);
            }
            if (uav) {
                EntityUtil.keepChunkLoaded(this, position());
                if (fakeOperatorPosition != null) {
                    EntityUtil.keepChunkLoaded(this, fakeOperatorPosition);
                }
            }
        }
        if (!VehicleSupport.isInterpolating(this)) {
            afterVehicleRot(xRot - xRotO, yRot - yRotO, zRot - zRotO);
        }
        tickParts();
        tickDecorations();
        updateOBBs();
    }

    private void tickState() {
        if (tickCount == 1) {
            for (Entity passenger : new ArrayList<>(getPassengers())) {
                passenger.stopRiding();
            }
        }
        if (isDestroyed()) {
            destroyedTick += 1;
            if (destroyedTick > 20 * 60) {
                this.discard();
            }
        }
        if (isHornOn() && (isDestroyed() || getDriver() == null)) {
            setHornOn(false);
        }
    }

    private void tickScripts() {
        BaseVehicleData<?> data = CommonAssetsManager.vehicleDataManager().getVehicleData().get(getVehicleId());
        if (data == null || data.getScripts().isEmpty()) {
            vehicleScripts = null;
            return;
        }
        if (vehicleScripts == null || vehicleScripts.getData() != data) {
            vehicleScripts = new VehicleScripts(this, data, CommonAssetsManager.INSTANCE.vehicleScriptManager());
        }
        vehicleScripts.tick();
    }

    protected void tickEnergy() {
        getCapability(VehicleCapabilityProvider.CAPABILITY).ifPresent(cap -> {
            float fuel = cap.getFuel();
            fuel = Math.max(0, fuel - energyInfo.energyConsumptionPerTick * getPower() / 100);
            setEnergy(fuel);
        });
    }

    protected void tickPower() {
        FluidState fluidState = level().getFluidState(BlockPos.containing(new Vec3(mainCubeOBB.obb().center())));
        if (!canWade && !fluidState.isEmpty()) {
            setPower(0);
            return;
        }
        if (getEnergy() == 0) {
            setPower(0);
            return;
        }
        if (isDestroyed()) {
            setPower(Math.max(getPower() - 10, 0));
            return;
        }
        setPower(Mth.clamp(getPower() + (isEngineOn() ? 1 : -5), 0, 100));
    }

    protected void tickEngineSpeed() {
        float engineSpeed = getEngineSpeed();
        if (hasPower() && engineSpeed <= 60) {
            setEngineSpeed(Math.max(engineSpeed + (isEngineOn() ? 1 : -1), 0));
        }
    }

    protected void tickGear() {
        if (!controlUnit.holdGear && hasConfiguredGears()) {
            Vec3 heading = VectorUtil.rotToVec(0, getYRot());
            double speed = getDeltaMovement().dot(heading);
            int gear = 0;
            if (Math.abs(speed) > 0.001) {
                var gears = speed > 0 ? gearSpeeds.tailMap(0, false) : gearSpeeds.headMap(0, false).descendingMap();
                for (var entry : gears.entrySet()) {
                    gear = entry.getKey();
                    if (Math.abs(speed) <= entry.getValue() + 1.0E-6) {
                        break;
                    }
                }
            }
            setGear(gear);
        }
    }

    protected void tickPhysics(Vec3 appliedForce) {
        if (hasSuspension() && travelY != 0) {
            setPos(getX(), getY() - travelY, getZ());
        }
        physicsEngine.tick(appliedForce);
    }

    private void tickOverload() {
        float overload = 1f;
        if (!onGround()) {
            Vec3 apparentAcceleration = getDeltaMovement().subtract(deltaMovementO).add(0, PhysicsEngine.G, 0);
            Vec3 upDirection = new Vec3(mainCubeOBB.obb().getAxes()[1]).normalize();
            overload = (float) (apparentAcceleration.dot(upDirection) / PhysicsEngine.G);
        }
        this.entityData.set(OVERLOAD, overload, true);
    }

    @Override
    public void move(@NotNull MoverType pType, Vec3 pPos) {
        this.setPos(this.getX() + pPos.x, this.getY() + pPos.y, this.getZ() + pPos.z);
    }

    @Override
    public boolean isInvulnerableTo(@NotNull DamageSource source) {
        return super.isInvulnerableTo(source)
                || (!AllConfigs.common.allowMeleeDamageVehicle.get() && source.is(DamageTypes.PLAYER_ATTACK));
    }

    @Override
    public boolean hurt(@NotNull DamageSource damageSource, float amount) {
        if (MinecraftForge.EVENT_BUS.post(new VehicleAttackEvent(this, damageSource, amount))) {
            return false;
        }
        if (this.isInvulnerableTo(damageSource)) {
            return false;
        } else {
            if (!level().isClientSide()) {
                this.level().broadcastDamageEvent(this, damageSource);
                DamageSystem.hurt(damageSource, amount, this);
                if (this.getHealth() <= 0) {
                    if (isDestroyed()) {
                        this.discard();
                    } else {
                        this.getPassengers().forEach(Entity::stopRiding);
                        setDestroyed();
                        VehicleExplosion vehicleExplosion = new VehicleExplosion(level(), damageSource.getEntity(), this, this.position(),
                                (float) mainCubeOBB.depth / 2, AllConfigs.common.vehicleExplosionHurtPassengerDamage.get().floatValue(), false, false);
                        vehicleExplosion.explode(Collections.singletonList(this));
                        VehiclePartSpawner.spawnDestroyedParts(this);
                    }
                }
            }
            this.markHurt();
            return true;
        }
    }

    public int passengerCapacity() {
        return seats.size();
    }

    public BakedModelInstance getVehicleModelInstance() {
        return vehicleModelInstance;
    }

    public BakedModelInstance getCabinModelInstance() {
        return cabinModelInstance;
    }

    public SoundEvent getEngineStartSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("engine_start")).orElse(null);
    }

    public SoundEvent getEngineStopSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("engine_stop")).orElse(null);
    }

    public SoundEvent getEngineIdleSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("engine_idle")).orElse(null);
    }

    public SoundEvent getEngineRunSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("engine_run")).orElse(null);
    }

    public SoundEvent getHornSound() {
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(getDisplayId());
        return displayOptional.map(display -> display.getSoundEvents().get("horn")).orElse(null);
    }

    public SoundEvent getHurtSound(@NotNull DamageSource pDamageSource) {
        return AllSounds.VEHICLE_HURT.get();
    }

    @OnlyIn(Dist.CLIENT)
    protected void tickSound() {
        boolean hornOn = isHornOn() && !isDestroyed();
        if (hornOn && hornSoundInstance == null) {
            SoundEvent hornSound = getHornSound();
            if (hornSound != null) {
                hornSoundInstance = new VehicleSound(hornSound, 4f, viewInfo.soundDistance, 1f, true, 5, true, true, getId());
                hornSoundInstance.play();
            }
        } else if (!hornOn && hornSoundInstance != null) {
            hornSoundInstance.stop();
            hornSoundInstance = null;
        }
        if (isDestroyed() && tickCount % 20 == 0) {
            Level level = this.level();
            level.playLocalSound(
                    this.getX(),
                    this.getY(),
                    this.getZ(),
                    SoundEvents.FIRE_AMBIENT,
                    SoundSource.BLOCKS,
                    0.6F + level.random.nextFloat() * 0.4F,
                    0.8F + level.random.nextFloat() * 0.4F,
                    false
            );
        }
    }

    @OnlyIn(Dist.CLIENT)
    protected void tickParticle() {
        Level level = level();
        if (!level.isClientSide()) {
            return;
        }
        if (mainCubeOBB != null && tickCount % 5 == 0 && getDeltaMovement().length() > 0.01f) {
            ParticleUtil.spawnWaterSurfaceBubbles(level, random, mainCubeOBB);
        }
        if (isDestroyed()) {
            if (destroyedTick < 20 * 30 && destroyedTick % 5 == 0) {
                ParticleUtil.spawnDestroyedVehicleCloud(level,
                        new Vec3(mainCubeOBB.obb().center()),
                        (float) Math.max(mainCubeOBB.width, mainCubeOBB.depth),
                        mainCubeOBB.height);
            }
            if (tickCount % 20 == 0) {
                ParticleUtil.spawnWreckageSmoke(level, getBoundingBox(), 5);
            }
        }
    }

    protected abstract Vec3 tickMove();

    public void resumeInterpolation(int steps) {
        if (lerpSteps > 0) {
            lerpSteps = steps;
        }
        lerpRotSteps = steps;
    }

    protected void tickPosAndRot() {
        this.xRotO = this.xRot;
        this.yRotO = this.yRot;
        this.zRotO = this.zRot;
        if (level().isClientSide()) {
            boolean carried = VehicleSupport.isInterpolating(this);
            if (this.lerpSteps > 0 && !carried) {
                double dX = this.getX() + (this.lerpX - this.getX()) / (double)this.lerpSteps;
                double dY = this.getY() + (this.lerpY - this.getY()) / (double)this.lerpSteps;
                double dZ = this.getZ() + (this.lerpZ - this.getZ()) / (double)this.lerpSteps;
                this.lerpSteps -= 1;
                this.setPos(dX, dY, dZ);
            }
            if (this.lerpRotSteps > 0) {
                float dXRot = Mth.wrapDegrees(lerpXRot - this.getXRot());
                float dYRot = carried ? 0 : Mth.wrapDegrees(lerpYRot - this.getYRot());
                float dZRot = Mth.wrapDegrees(lerpZRot - this.getZRot());
                if (Math.abs(dYRot) > 90 && Math.abs(dZRot) > 90) {
                    this.xRot = Mth.wrapDegrees(180 - this.xRot);
                    this.xRotO = Mth.wrapDegrees(180 - this.xRotO);
                    this.yRot += Math.signum(dYRot) * 180;
                    this.yRotO += Math.signum(dYRot) * 180;
                    this.zRot += Math.signum(dZRot) * 180;
                    this.zRotO += Math.signum(dZRot) * 180;
                    dXRot = Mth.wrapDegrees(lerpXRot - this.getXRot());
                    dYRot = Mth.wrapDegrees(lerpYRot - this.getYRot());
                    dZRot = Mth.wrapDegrees(lerpZRot - this.getZRot());
                }
                this.setXRot(this.getXRot() + dXRot / this.lerpRotSteps);
                this.setYRot(this.getYRot() + dYRot / this.lerpRotSteps);
                this.setZRot(this.getZRot() + dZRot / this.lerpRotSteps);
                this.lerpRotSteps -= 1;
            }
        }
    }

    protected void tickParts() {
        partUnits.forEach(PartUnit::tick);
    }

    protected void tickDecorations() {
        decorationUnits.values().forEach(PartUnit::tick);
    }

    public void afterVehicleRot(float dXRot, float dYRot, float dZRot) {
        partUnits.forEach(partUnit -> partUnit.afterVehicleRot(dXRot, dYRot, dZRot));
        if (level().isClientSide()) {
            LocalVehiclePlayer instance = LocalVehiclePlayer.instance;
            Player player = instance.getPlayer();
            WeaponUnit weaponUnit = instance.getWeaponUnit();
            if (player.getVehicle() == this && (!driverXYRotControl || player != getDriver())) {
                boolean rotTp = viewInfo.passengerViewRot.rotByVehicleInThirdPerson
                        && instance.viewType == LocalVehiclePlayer.ViewType.THIRD_PERSON;
                boolean rotOp = viewInfo.passengerViewRot.rotByVehicleInOperator
                        && instance.viewType == LocalVehiclePlayer.ViewType.OPERATOR 
                        && !(weaponUnit != null && weaponUnit.withStabilizer());
                if (rotTp || rotOp) {
                    float passengerYRotDelta = Mth.wrapDegrees(dYRot);
                    if (rotOp) {
                        Quaternionf passengerRotation = rotYXZ().mul(rotYXZ(0.0F).invert())
                                .rotateY(Math.toRadians(-player.getYRot()))
                                .rotateX(Math.toRadians(player.getXRot()));
                        Vec2 passengerRot = VectorUtil.vecToRot(new Vec3(
                                passengerRotation.transform(new Vector3f(0, 0, 1))));
                        float passengerXRotDelta = passengerRot.x - player.getXRot();
                        passengerYRotDelta = Mth.wrapDegrees(passengerRot.y - player.getYRot());
                        player.xRotO += passengerXRotDelta;
                        player.setXRot(passengerRot.x);
                    }
                    player.yRotO += passengerYRotDelta;
                    player.setYRot(player.getYRot() + passengerYRotDelta);
                    player.setYBodyRot(player.yBodyRot + passengerYRotDelta);
                }
            }
        } else {
            getPassengers().stream()
                    .filter(passenger -> !(passenger instanceof Player))
                    .forEach(passenger -> {
                        passenger.yRotO = passenger.yRotO + dYRot;
                        passenger.setYRot(passenger.getYRot() + dYRot);
                    });
        }
    }

    @Override
    public List<OBB> getOBBs() {
        List<OBB> vehicleOBBs = new ArrayList<>(vehicleCubeOBBs.size());
        for (VehicleCubeOBB cube : vehicleCubeOBBs) {
            vehicleOBBs.add(cube.obb());
        }
        for (PartUnit<?> partUnit : partUnits) {
            if (!partUnit.isDetached()) {
                vehicleOBBs.addAll(partUnit.getOBBs());
            }
        }
        return vehicleOBBs;
    }

    @Override
    public void updateOBBs() {
        List<VehicleCubeOBB> allCubeOBBS = new ArrayList<>(this.vehicleCubeOBBs);
        for (PartUnit<?> partUnit : partUnits) {
            allCubeOBBS.addAll(partUnit.getPartCubeOBBs());
        }
        allCubeOBBS.forEach(cubeOBB -> cubeOBB.update(this));
        mainCubeOBB.update(this);
    }

    @Override
    public AABB makeBoundingBox() {
        if (remote || !dataInitialized) {
            return AABB.ofSize(position(), 1, 1, 1);
        }
        List<OBB> vehicleOBBs = getOBBs();
        if (vehicleOBBs.isEmpty()) {
            return AABB.ofSize(position(), 1, 1, 1);
        }
        vehicleOBBs.add(mainCubeOBB.obb());
        return OBB.toAABB(vehicleOBBs);
    }

    @Override
    protected void addPassenger(Entity pPassenger) {
        if (pPassenger instanceof LivingEntity livingEntity) {
            onEnterVehicle(livingEntity);
            super.addPassenger(pPassenger);
        }
    }

    @Override
    protected void removePassenger(Entity pPassenger) {
        if (pPassenger instanceof LivingEntity livingEntity) {
            Vec3 dismountLocation = null;
            PartUnit<?> partUnit = getOwnOperatorUnit(livingEntity);
            if (partUnit != null) {
                dismountLocation = partUnit.worldDismountPosition();
            }
            if (dismountLocation == null) {
                DoorUnit doorUnit = getNearestDoorUnit(livingEntity);
                if (doorUnit != null) {
                    dismountLocation = doorUnit.worldDoorExitPosition().subtract(0, pPassenger.getEyeHeight() / 2, 0);
                }
            }
            if (dismountLocation == null) {
                dismountLocation = relativeRotPos(position().add(mainCubeOBB.obb().extents().x + 1, 1, partUnit != null ? partUnit.getSeatOffset().z : 0), false);
            }
            dismountLocations.put(livingEntity, dismountLocation);
            super.removePassenger(pPassenger);
            onLeaveVehicle(livingEntity);
        }
    }

    public void onEnterVehicle(LivingEntity livingEntity) {
        if (!level().isClientSide()) {
            if (uav) {
                if (livingEntity instanceof ServerPlayer serverPlayer && tickCount != 0) {
                    fakeOperatorPosition = livingEntity.position();
                    fakeOperator = new FakePlayer(AllEntities.FAKE_PLAYER.get(), level());
                    fakeOperator.spawn(serverPlayer);
                    fakeOperator.setPos(fakeOperatorPosition);
                    level().addFreshEntity(fakeOperator);
                    livingEntity.teleportTo(this.position().x, this.position().y, this.position().z);
                }
            }
            ServerLevel serverLevel = (ServerLevel) level();
            Seat targetSeat = null;
            if (livingEntity instanceof ServerPlayer serverPlayer) {
                // 优先取交互到的门所对应的乘位
                Vec3 eyePosition = serverPlayer.getEyePosition();
                PartUnit<?> partUnit = VectorUtil.hitPartUnit(this, eyePosition, eyePosition.add(serverPlayer.getLookAngle().scale(4)));
                if (partUnit instanceof DoorUnit doorUnit && doorUnit.getSeatUnitOfDoor() != null) {
                    Optional<Seat> doorSeat = seats.stream().filter(seat -> seat.partUnit == doorUnit.getSeatUnitOfDoor()).findFirst();
                    if (doorSeat.isPresent()) {
                        targetSeat = doorSeat.get();
                        if (targetSeat.passengerId != -1) {
                            return;
                        }
                    }
                }
            }
            if (targetSeat == null) {
                Optional<Seat> emptySeatOptional = seats.stream().filter(seat -> seat.passengerId == -1).findFirst();
                if (emptySeatOptional.isEmpty()) {
                    return;
                }
                targetSeat = emptySeatOptional.get();
            }
            if (targetSeat.seatIndex == 0) {
                controlUnit.setOperator(livingEntity);
                toggleEngine(true);
                partUnits.forEach(partUnit -> {
                    if (partUnit instanceof DoorUnit doorUnit) {
                        doorUnit.setOn(false);
                    }
                });
            }
            targetSeat.partUnit.setOwner(livingEntity);
            targetSeat.passengerId = livingEntity.getId();
            for (ServerPlayer serverPlayer : serverLevel.players()) {
                Channel.CHANNEL.send(PacketDistributor.PLAYER.with(() -> serverPlayer), new ServerVehicleSeatsChange(this));
            }
        }
        livingEntity.setSprinting(false);
    }

    public void onLeaveVehicle(LivingEntity pPassenger) {
        if (!level().isClientSide()) {
            Optional<Seat> ownSeat = seats.stream().filter(seat -> seat.passengerId == pPassenger.getId()).findFirst();
            if (!ownSeat.isPresent()) {
                return;
            }
            Seat seat = ownSeat.get();
            if (seat.seatIndex == 0) {
                controlUnit.setOperator(null);
                setHornOn(false);
            }
            seat.partUnit.setOwner(null);
            seat.passengerId = -1;
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> this), new ServerVehicleSeatsChange(this));
        } else {
            LocalVehiclePlayer instance = LocalVehiclePlayer.instance;
            if (pPassenger == instance.getPlayer() && instance.toLeave) {
                instance.toSeat(null, this);
                if (warningReceiver != null) {
                    warningReceiver.clear();
                }
            }
        }
    }

    public boolean changeSeat(LivingEntity pPassenger, int toSeatIndex) {
        if (toSeatIndex <= seats.size() && seats.get(toSeatIndex).passengerId == -1) {
            Optional<Seat> ownSeat = seats.stream().filter(seat -> seat.passengerId == pPassenger.getId()).findFirst();
            if (ownSeat.isPresent()) {
                Seat seat = ownSeat.get();
                if (seat.seatIndex == 0) {
                    controlUnit.setOperator(null);
                    setHornOn(false);
                }
                seat.partUnit.setOwner(null);
                seat.passengerId = -1;
            }
            Seat toSeat = seats.get(toSeatIndex);
            if (toSeat.seatIndex == 0) {
                controlUnit.setOperator(pPassenger);
                toggleEngine(true);
            }
            toSeat.partUnit.setOwner(pPassenger);
            toSeat.passengerId = pPassenger.getId();
            toSeat.partUnit.applySeatRot(pPassenger);
            Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> this), new ServerVehicleSeatsChange(this));
            return true;
        }
        return false;
    }

    @OnlyIn(Dist.CLIENT)
    private void setSeats(int[] ids) {
        LocalVehiclePlayer instance = LocalVehiclePlayer.instance;
        Player player = instance.getPlayer();
        List<Integer> passengerIdsBySeat = new ArrayList<>();
        for (int id : ids) {
            passengerIdsBySeat.add(id);
        }
        if (seats.stream().anyMatch(seat -> seat.passengerId == player.getId())
                && !passengerIdsBySeat.contains(player.getId())) {
            instance.toLeave = true;
        }
        for (int index = 0; index < passengerIdsBySeat.size(); index += 1) {
            Seat seat = seats.get(index);
            Integer id = passengerIdsBySeat.get(index);
            if (id != -1) {
                if (index == 0) {
                    controlUnit.setOperatorId(id);
                }
                seat.partUnit.setOwnerId(id);
                seat.passengerId = id;
                if (seat.passengerId == player.getId()) {
                    instance.toSeat(seat, this);
                }
            } else {
                if (index == 0) {
                    controlUnit.setOperator(null);
                }
                seat.partUnit.setOwner(null);
                seat.passengerId = -1;
            }
        }
    }

    public void onClientVehicleChangeSeat(ClientVehicleChangeSeat message, Player player) {
        changeSeat(player, message.toSeat);
    }

    public void onClientVehicleAction(ClientVehicleAction message, Player player) {
        if (player != null && player.level().getEntity(message.vehicleEntityId) instanceof AbstractVehicle vehicle) {
            if (message.leaveVehicle) {
                player.stopRiding();
            } else if (message.toggleEngine) {
                vehicle.toggleEngine(null);
            } else if (message.hornOn != null) {
                if (vehicle.getDriver() == player && !vehicle.isDestroyed()) {
                    vehicle.setHornOn(message.hornOn);
                }
            } else if (message.lightGroup != null) {
                if (vehicle.canControlLights(player)) {
                    vehicle.setLightsOn(message.lightGroup, !vehicle.areAllLightsOn(message.lightGroup));
                }
            } else if (message.lockEntity) {
                PartUnit<?> partUnit = vehicle.getOwnOperatorUnit(player);
                if (partUnit instanceof WeaponUnit weaponUnit) {
                    weaponUnit.setLockedEntity(player.level().getEntity(message.lockedEntityId));
                }
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    public static void onServerVehicleSeatsChange(ServerVehicleSeatsChange message) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        if (level.getEntity(message.vehicleEntityId) instanceof AbstractVehicle vehicle) {
            vehicle.setSeats(message.passengerIdsBySeat);
        }
    }

    @Override
    protected boolean canAddPassenger(@NotNull Entity pPassenger) {
        return seats.stream().anyMatch(seat -> seat.passengerId == -1);
    }

    @Override
    public InteractionResult interact(Player pPlayer, InteractionHand pHand) {
        if (uav) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide()) {
            if (isDestroyed()) {
                this.openCustomInventoryScreen(pPlayer);
                return InteractionResult.SUCCESS;
            }
            if (pHand == InteractionHand.MAIN_HAND) {
                ItemStack itemStack = pPlayer.getItemInHand(pHand);
                if (itemStack.getItem() instanceof VehicleItem) {
                    return InteractionResult.PASS;
                }
                if (pPlayer.startRiding(this)) {
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @OnlyIn(Dist.CLIENT)
    public Vec3 thirdPersonPosition(float partialTick) {
        Vec3 offset = getViewInfo().thirdPersonCenterOffset.lerp(getViewInfo().thirdPersonCenterOffsetZoomed, getViewZoomProgress());
        Matrix3f axisRollMat = new Matrix3f();
        Quaternionf q = new Quaternionf();
        float vehicleYRot = partialTick == 1.0F ? this.getYRot() : this.getViewYRot(partialTick);
        q.rotateY(Math.toRadians(-vehicleYRot));
        q.get(axisRollMat);
        Vector3f rotPos = axisRollMat.transform(offset.subtract(centerOffset).toVector3f());
        return position(partialTick).add(centerOffset).add(new Vec3(rotPos));
    }

    @OnlyIn(Dist.CLIENT)
    public double thirdPersonDistance(float cameraXRot) {
        double distance = Math.max(0, getViewInfo().thirdPersonDistance
                - cameraXRot / 90 * getViewInfo().thirdPersonCenterOffset.y);
        return Mth.lerp(getViewZoomProgress(), distance, getViewInfo().thirdPersonDistanceZoomed);
    }

    @OnlyIn(Dist.CLIENT)
    protected double getViewZoomProgress() {
        return viewZoomSmoother.update(isViewZoomed() ? 1 : 0);
    }

    @NotNull
    @Override
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity pPassenger) {
        if (uav) {
            if (fakeOperator != null) {
                Vec3 position = fakeOperator.position();
                fakeOperatorPosition = null;
                pPassenger.setYRot(fakeOperator.getYRot());
                pPassenger.setYBodyRot(fakeOperator.yBodyRot);
                pPassenger.setXRot(fakeOperator.getXRot());
                return position;
            } else if (fakeOperatorPosition != null) {
                // 可能是服务端崩溃或客户端异常退出
                return fakeOperatorPosition;
            }
        }
        return dismountLocations.getOrDefault(pPassenger, super.getDismountLocationForPassenger(pPassenger));
    }

    @Override
    protected void positionRider(@NotNull Entity pPassenger, Entity.MoveFunction pCallback) {
        if (!(pPassenger instanceof LivingEntity living)) {
            super.positionRider(pPassenger, pCallback);
            return;
        }
        PartUnit<?> partUnit = getOwnOperatorUnit(living);
        if (partUnit != null) {
            Vec3 pos = partUnit.worldSeatPosition();
            pCallback.accept(pPassenger, pos.x, pos.y, pos.z);
        } else {
            super.positionRider(pPassenger, pCallback);
        }
    }

    public LivingEntity getDriver() {
        return controlUnit.getOperator();
    }

    @Override
    public LivingEntity getControllingPassenger() {
        if (level().isClientSide()) {
            return null;
        } else {
            return getDriver();
        }
    }

    public PartUnit<?> getOwnOperatorUnit(LivingEntity pPassenger) {
        if (pPassenger == null) {
            return null;
        }
        Optional<Seat> ownSeat = seats.stream().filter(seat -> seat.passengerId == pPassenger.getId()).findFirst();
        return ownSeat.map(seat -> seat.partUnit).orElse(null);
    }

    public void playVehicleSound(SoundEvent soundEvent, boolean on) {
        playVehicleSound(soundEvent, Vec3.ZERO, 1f, 1f, 1f, false, 0, false, false, on);
    }

    public void playVehicleSound(SoundEvent soundEvent, Vec3 offset,
                                 float volume, float distance, float pitch, boolean loop,
                                 int fadeTicks, boolean fadeIn, boolean fadeOut, boolean on) {
        ServerSoundEvent message = new ServerSoundEvent(getId(), soundEvent.getLocation().toString(), offset,
                volume, distance, pitch, loop, fadeTicks, fadeIn, fadeOut, on);
        if (level().isClientSide()) {
            SoundManager.handle(message);
            return;
        }
        Channel.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> this), message);
    }

    public List<PartUnit<?>> getPartUnits() {
        return partUnits;
    }

    public Optional<PartUnit<?>> getPartUnit(int index) {
        if (index >= 0 && index < partUnits.size()) {
            return Optional.of(partUnits.get(index));
        }
        return Optional.empty();
    }

    public DoorUnit getNearestDoorUnit(LivingEntity livingEntity) {
        PartUnit<?> seatUnit = getOwnOperatorUnit(livingEntity);
        double minDistance = Double.MAX_VALUE;
        DoorUnit nearestDoorUnit = null;
        for (PartUnit<?> partUnit : getPartUnits()) {
            if (partUnit instanceof DoorUnit doorUnit) {
                if (doorUnit.getSeatUnitOfDoor() != null && doorUnit.getSeatUnitOfDoor() == seatUnit) {
                    return doorUnit;
                }
                Vec3 doorPosition = seatUnit == null ? doorUnit.worldPosition(doorUnit.getPivotOffset()) : doorUnit.worldDoorExitPosition();
                double distance = doorPosition.distanceTo(livingEntity.position());
                if (distance < minDistance) {
                    minDistance = distance;
                    nearestDoorUnit = doorUnit;
                }
            }
        }
        return nearestDoorUnit;
    }

    public Optional<PartUnit<?>> getPartUnit(String id) {
        return Optional.ofNullable(partUnitMap.get(id));
    }

    public List<SuspensionUnit<?>> getSuspensionUnits() {
        return suspensionUnits;
    }

    public boolean canControlLights(Player player) {
        if (player == null || player.getVehicle() != this || getDriver() != player || isDestroyed()) {
            return false;
        }
        return partUnits.stream().anyMatch(partUnit -> partUnit instanceof LightUnit light && light.getData().isManuallyControlled());
    }

    public boolean areAllLightsOn(String group) {
        boolean hasLights = false;
        for (PartUnit<?> partUnit : partUnits) {
            if (partUnit instanceof LightUnit light && light.getData().isManuallyControlled()
                    && light.getData().getGroup().equals(group)) {
                if (!light.isOn()) {
                    return false;
                }
                hasLights = true;
            }
        }
        return hasLights;
    }

    public void setLightsOn(@Nullable String group, boolean on) {
        for (PartUnit<?> partUnit : partUnits) {
            if (partUnit instanceof LightUnit light && light.getData().isManuallyControlled()
                    && (group == null || light.getData().getGroup().equals(group))) {
                light.setOn(on);
            }
        }
    }

    public boolean hasSuspension() {
        return !suspensionUnits.isEmpty();
    }

    protected float getSuspensionPowerScale() {
        if (!hasSuspension()) {
            return 1;
        }
        int intactCount = 0;
        for (SuspensionUnit<?> suspension : suspensionUnits) {
            if (!suspension.isDestroyed() && !suspension.isDetached()) {
                intactCount++;
            }
        }
        return (float) intactCount / suspensionUnits.size();
    }

    public Map<String, DecorationUnit> getDecorationUnits() {
        return decorationUnits;
    }

    public HashSet<BulletHoleParticle> getBulletHoleParticles() {
        return bulletHoleParticles;
    }

    public List<VehicleCubeOBB> getVehicleCubeOBBs() {
        return vehicleCubeOBBs;
    }

    public VehicleCubeOBB getMainCubeOBB() {
        return mainCubeOBB;
    }

    public double getStructureLength() {
        return structureLength;
    }

    public float getXRot() {
        return this.xRot;
    }

    public void setXRot(float rot) {
        if (!level().isClientSide()) {
            this.entityData.set(X_ROT, rot, true);
        }
        this.xRot = rot;
    }

    public float getYRot() {
        return this.yRot;
    }

    public void setYRot(float rot) {
        if (!level().isClientSide()) {
            this.entityData.set(Y_ROT, rot, true);
        }
        this.yRot = rot;
    }

    public float getZRot() {
        return this.zRot;
    }

    public void setZRot(float rot) {
        this.zRot = rot;
        if (!level().isClientSide()) {
            this.entityData.set(Z_ROT, this.zRot, true);
        }
    }

    public float getViewXRot(float pPartialTicks) {
        return pPartialTicks == 1.0F ? this.getXRot() : Mth.lerp(pPartialTicks, this.xRotO, this.getXRot());
    }

    public float getViewYRot(float pPartialTicks) {
        float dYRot = yRot - yRotO;
        if (Math.abs(dYRot) > 180) {
            yRotO += Math.signum(dYRot) * 360;
        }
        return pPartialTicks == 1.0F ? this.getYRot() : Mth.lerp(pPartialTicks, this.yRotO, this.getYRot());
    }

    public float getViewZRot(float pPartialTicks) {
        return pPartialTicks == 1.0F ? this.getZRot() : Mth.lerp(pPartialTicks, this.zRotO, this.getZRot());
    }

    public Quaternionf rotYXZ(float partialTick) {
        if (partialTick == 1.0F) {
            return rotYXZ();
        }
        Quaternionf previousRotation = new Quaternionf()
                .rotateY(Math.toRadians(-yRotO))
                .rotateX(Math.toRadians(xRotO))
                .rotateZ(Math.toRadians(zRotO));
        return previousRotation.slerp(rotYXZ(), partialTick);
    }

    public Quaternionf rotYXZ() {
        Quaternionf q = new Quaternionf();
        q.rotateY(Math.toRadians(-yRot))
                .rotateX(Math.toRadians(xRot))
                .rotateZ(Math.toRadians(zRot));
        return q;
    }

    public Vec3 position(float partialTick) {
        if (partialTick == 1.0F) {
            return position();
        }
        return new Vec3(Mth.lerp(partialTick, xo, getX()),
                Mth.lerp(partialTick, yo, getY()),
                Mth.lerp(partialTick, zo, getZ()));
    }

    public Vector3f[] axes() {
        Vector3f[] axes = new Vector3f[]{
                new Vector3f(1, 0, 0),
                new Vector3f(0, 1, 0),
                new Vector3f(0, 0, 1)};
        Quaternionf rotation = rotYXZ();
        rotation.transform(axes[0]);
        rotation.transform(axes[1]);
        rotation.transform(axes[2]);
        return axes;
    }

    /**
     * 某世界坐标随载具三轴旋转后或前的新坐标
     */
    public Vec3 relativeRotPos(Vec3 worldPos, boolean reverse) {
        Vec3 center = position().add(centerOffset);
        return relativeRotDirection(worldPos.subtract(center), reverse).add(center);
    }

    /**
     * 某世界坐标系下的向量随载具三轴旋转后或前的向量
     */
    public Vec3 relativeRotDirection(Vec3 worldDirection, boolean reverse) {
        Quaternionf q = rotYXZ();
        Matrix3f axisRollMat = new Matrix3f();
        q.get(axisRollMat);
        if (reverse) {
            axisRollMat = axisRollMat.transpose();
        }
        return new Vec3(axisRollMat.transform(worldDirection.toVector3f()));
    }

    public abstract void shoot(int partUnitIndex, int weaponIndex, List<AimContext> aimContexts, @Nullable LivingEntity operator);

    public float getOverload() {
        return this.entityData.get(OVERLOAD);
    }

    public float getEnergy() {
        float amount = entityData.get(ENERGY);
        if (amount == 0 && AllConfigs.common.infiniteFuel.get()) {
            amount = Float.MIN_VALUE;
        }
        return amount;
    }

    public void setEnergy(float amount) {
        getCapability(VehicleCapabilityProvider.CAPABILITY).ifPresent(cap -> {
            cap.setFuel(amount);
            entityData.set(ENERGY, amount);
            physicsEngine.physicsInfo.mass = curbWeight + amount;
        });
    }

    public float addEnergy(float amount) {
        float fuel = getEnergy();
        float space = energyInfo.energyCapacity - fuel;
        if (space > amount) {
            setEnergy(fuel + amount);
            return 0;
        } else {
            setEnergy(energyInfo.energyCapacity);
            return amount - space;
        }
    }

    public ViewInfo getViewInfo() {
        return viewInfo;
    }

    public boolean isViewZoomed() {
        return viewZoomed;
    }

    public void toggleViewZoom() {
        viewZoomed = !viewZoomed;
    }

    public float getPower() {
        return entityData.get(POWER);
    }

    public void setPower(float power) {
        entityData.set(POWER, power);
    }

    public int getGear() {
        return entityData.get(GEAR);
    }

    public void setGear(int gear) {
        entityData.set(GEAR, gear);
    }

    public boolean hasConfiguredGears() {
        return !gearSpeeds.isEmpty();
    }

    public void shiftGear(boolean up) {
        if (!hasConfiguredGears()) {
            return;
        }
        Integer next = up ? gearSpeeds.higherKey(getGear()) : gearSpeeds.lowerKey(getGear());
        if (next != null) {
            setGear(next);
        }
        controlUnit.holdGear = true;
    }

    protected float manualTargetSpeed(float maxForward, float maxBackward) {
        int gear = getGear();
        float speed = gearSpeeds.getOrDefault(gear, 0f);
        return gear > 0 ? Math.min(speed, maxForward) : gear < 0 ? -Math.min(speed, maxBackward) : 0;
    }

    protected float driveEngineSpeedLimit() {
        int gear = getGear();
        if (!controlUnit.holdGear || gear == 0) {
            return 100f;
        }
        var gears = gear > 0 ? gearSpeeds.tailMap(0, false) : gearSpeeds.headMap(0, false).descendingMap();
        int rank = gears.headMap(gear, true).size();
        return 60f + 40f * rank / gears.size();
    }

    public float getEngineSpeed() {
        return entityData.get(ENGINE_SPEED);
    }

    public void setEngineSpeed(float engineSpeed) {
        entityData.set(ENGINE_SPEED, engineSpeed);
    }

    public boolean hasPower() {
        return getPower() > 20;
    }

    public void toggleEngine(Boolean on) {
        entityData.set(ENGINE_ON, on == null ? !isEngineOn() : on);
    }

    public boolean isEngineOn() {
        return entityData.get(ENGINE_ON);
    }

    public boolean isHornOn() {
        return entityData.get(HORN_ON);
    }

    public void setHornOn(boolean on) {
        entityData.set(HORN_ON, on);
    }

    public boolean isDestroyed() {
        return entityData.get(DESTROYED);
    }

    public void setDestroyed() {
        this.entityData.set(DESTROYED, true);
        this.setHealth(this.getMaxHealth());
        this.destroyedTick = 0;
    }

    @Override
    public Vec3 getLightProbePosition(float pPartialTicks) {
        if (mainCubeOBB == null) {
            return position();
        }
        return new Vec3(mainCubeOBB.obb().center());
    }

    @Override
    public Team getTeam() {
        if (!remote) {
            Entity driver = getDriver();
            if (driver == null) {
                return null;
            }
            return driver.getTeam();
        } else {
            return remoteTeam;
        }
    }

    @Override
    public void push(@NotNull Entity pEntity) {
        if (!collision) {
            return;
        }
        if (this.isPassengerOfSameVehicle(pEntity)) {
            return;
        }
        if (pEntity instanceof AbstractVehicle vehicle) {
            physicsEngine.push(vehicle.physicsEngine);
            return;
        }
        OBB mainCubeOBB = getMainCubeOBB().obb();
        AABB entityAABB = pEntity.getBoundingBox();
        if (!OBB.isColliding(mainCubeOBB, entityAABB)) {
            return;
        }
        Vec3 contactNormal = new Vec3(mainCubeOBB.calculateMTV(entityAABB));
        if (contactNormal.dot(getDeltaMovement()) <= 0) {
            return;
        }
        impact(pEntity);
    }

    @Override
    public void support(Entity pEntity) {
        if (pEntity.noPhysics || pEntity.isPassenger() || this.noPhysics || !collision) {
            return;
        }
        if (VehicleSupport.isSupportedBy(pEntity, this) && pEntity.getDeltaMovement().y <= 0) {
            return;
        }
        SupportCollision.push(pEntity, this);
    }

    public Vec3 collideEntity(Entity pEntity, AABB entityAABB, List<OBB> obbs) {
        Vec3 push = Vec3.ZERO;
        for (OBB obb : obbs) {
            if (!OBB.isColliding(obb, entityAABB)) {
                continue;
            }
            Vec3 mtv = new Vec3(obb.calculateMTV(entityAABB));
            if (mtv.lengthSqr() == 0) {
                continue;
            }
            if (SupportCollision.isFloor(mtv)) {
                VehicleSupport.attach(pEntity, this);
                continue;
            }
            if (this.level().isClientSide() && !pEntity.isPushable()) {
                continue;
            }
            double horizontal = mtv.horizontalDistanceSqr();
            if (horizontal > mtv.y * mtv.y) {
                // 侧壁只水平推开，补足沿法线的分离距离
                mtv = mtv.multiply(1, 0, 1).scale(mtv.lengthSqr() / horizontal);
            }
            // 只消除撞向侧壁或顶面的速度
            Vec3 velocity = pEntity.getDeltaMovement();
            double projection = velocity.dot(mtv) / mtv.lengthSqr();
            if (projection < 0) {
                pEntity.setDeltaMovement(velocity.subtract(mtv.scale(projection)));
            }
            if (mtv.y < 0) {
                mtv = SupportCollision.ceilingPush(pEntity, this, entityAABB, obbs, mtv);
            }
            entityAABB = entityAABB.move(mtv);
            push = push.add(mtv);
        }
        return push;
    }

    public void impact(Entity entity) {
        if (this.equals(entity.getVehicle()) || VehicleSupport.isSupportedBy(entity, this)) {
            return;
        }
        LivingEntity driver = getDriver();
        if (entity instanceof TamableAnimal tamableAnimal) {
            if (tamableAnimal.getOwner() == driver) {
                return;
            }
        }
        if (entity instanceof AbstractVehicle vehicle) {
            if (vehicle.hurtTick > 0) {
                return;
            }
        }
        double velocity = this.getDeltaMovement().length();
        if (velocity <= 0.1) {
            return;
        }
        double entityVelocity = entity.getDeltaMovement().dot(this.getDeltaMovement()) / velocity;
        double relVelocity = (velocity - entityVelocity) * 10;
        if (relVelocity > 1) {
            entity.hurt(AllDamageTypes.Sources.vehicleCollision(level().registryAccess(), this, this.getDriver(), null),
                    (float) (0.5 * (curbWeight / PhysicsHelper.KILOGRAMS_PER_TONNE) * relVelocity * relVelocity));
        }
    }

    public void triggerPosRotUpdate() {
        ClientboundMoveEntityPacket.PosRot packet = new ClientboundMoveEntityPacket.PosRot(this.getId(), (byte) 0, (byte) 0, (byte) 0, (byte) 0, (byte) 0, this.onGround());
        ((ServerLevel) this.level()).getChunkSource().broadcast(this, packet);
    }

    public void aiStep() {
        Vec3 v = this.getDeltaMovement();
        double dx = v.x;
        double dy = v.y;
        double dz = v.z;
        if (Math.abs(v.x) < 0.001D) {
            dx = 0.0D;
        }
        if (Math.abs(v.y) < 0.001D) {
            dy = 0.0D;
        }
        if (Math.abs(v.z) < 0.001D) {
            dz = 0.0D;
        }
        this.setDeltaMovement(dx, dy, dz);

        this.level().getProfiler().push("travel");
        if (!VehicleSupport.isInterpolating(this)) {
            travelY = dy;
            this.move(MoverType.SELF, this.getDeltaMovement());
        }
        this.level().getProfiler().pop();

        this.level().getProfiler().push("push");
        {
            this.pushEntities();
        }
        this.level().getProfiler().pop();
    }

    public static class Seat {

        public final Integer seatIndex;
        public final PartUnit<?> partUnit;
        public Integer passengerId;

        public Seat(Integer seatIndex, PartUnit<?> partUnit) {
            this.seatIndex = seatIndex;
            this.partUnit = partUnit;
            this.passengerId = -1;
        }

    }

    @Deprecated
    @Nullable
    public ResourceLocation getStructureModel() {
        ResourceLocation id = this.getVehicleId();
        return YwzjVehicle.resourceLocation(id.getNamespace() + ":entity/" + id.getPath());
    }

}

package org.ywzj.vehicle.vehicle.weapon.seeker;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.minecraftforge.entity.PartEntity;
import org.ywzj.vehicle.api.entity.TargetObstruction;
import org.ywzj.vehicle.api.scripts.math.ScriptVec3;
import org.ywzj.vehicle.custom.part.data.WeaponUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.entity.weapon.MissileEntity;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.AmmoManager;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.RadarUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

public class Radar {

    public static Entity checkTarget(Entity fromEntity, List<Entity> entities, Entity target) {
        if (!entities.contains(target)) {
            return null;
        }
        // 干扰物
        List<TargetObstruction> obstructions = entities.stream()
                .filter(entity -> entity instanceof TargetObstruction && entity.distanceTo(target) < 16)
                .map(TargetObstruction.class::cast)
                .toList();
        int rcsWeight = rcsWeight(fromEntity, target);
        int totalWeight = rcsWeight + obstructions.size();
        if (totalWeight == 0) {
            return target;
        }
        int randomIndex = ThreadLocalRandom.current().nextInt(totalWeight);
        if (randomIndex < rcsWeight) {
            return target;
        } else {
            return (Entity) obstructions.get(randomIndex - rcsWeight);
        }
    }

    public static List<Entity> scanTargets(Entity radarOwner, Vec3 worldRadarPosition, double maxScanDistance, Function<Vec3, Boolean> check) {
        Level level = radarOwner.level();
        List<Entity> scannedEntities = new ArrayList<>();
        double maxScanDistanceSqr = maxScanDistance * maxScanDistance;
        AABB scanBox = new AABB(worldRadarPosition.subtract(maxScanDistance, maxScanDistance, maxScanDistance),
                worldRadarPosition.add(maxScanDistance, maxScanDistance, maxScanDistance));
        for (Entity entity : level.isClientSide() ? getClientLevelEntities(radarOwner, scanBox) : AmmoManager.getEntities(radarOwner, scanBox, EntitySelector.NO_SPECTATORS)) {
            // 基础校验
            if (entity.getVehicle() != null
                    || !entity.isAlive()
                    || entity instanceof PartEntity<?>
                    || entity.getBoundingBox().getSize() < 1
                    || entity.distanceToSqr(radarOwner) > maxScanDistanceSqr) {
                continue;
            }
            // 在当前扫描范围
            if (!check.apply(entity.getBoundingBox().getCenter())) {
                continue;
            }
            scannedEntities.add(entity);
        }
        return scannedEntities;
    }

    public static List<Entity> detectTargets(Entity radarOwner, Vec3 worldRadarPosition, double maxScanDistance, boolean antiGround, Function<Vec3, Boolean> check) {
        Level level = radarOwner.level();
        List<Entity> detectedEntities = new ArrayList<>();
        List<TargetObstruction> targetObstructions = new ArrayList<>();
        double maxScanDistanceSqr = maxScanDistance * maxScanDistance;
        AABB scanBox = new AABB(worldRadarPosition.subtract(maxScanDistance, maxScanDistance, maxScanDistance),
                worldRadarPosition.add(maxScanDistance, maxScanDistance, maxScanDistance));
        for (Entity entity : level.isClientSide() ? getClientLevelEntities(radarOwner, scanBox) : AmmoManager.getEntities(radarOwner, scanBox, EntitySelector.NO_SPECTATORS)) {
            float rcs = 1;
            if (entity instanceof AbstractVehicle vehicle) {
                if (vehicle.isDestroyed()) {
                    continue;
                } else {
                    rcs = vehicle.physicsEngine.physicsInfo.radarCrossSection;
                }
            }
            // 基础校验
            if (entity.getVehicle() != null
                    || !entity.isAlive()
                    || entity instanceof PartEntity<?>
                    || entity.getBoundingBox().getSize() < 1
                    || entity.distanceToSqr(radarOwner) > maxScanDistanceSqr * rcs * rcs) {
                continue;
            }
            // 在当前扫描范围
            if (!check.apply(entity.getBoundingBox().getCenter())) {
                continue;
            }
            // 背景无回波
            if (!antiGround) {
                Vec3 entityPos = entity.position();
                Vec3 checkPos = entityPos.add(entityPos.subtract(worldRadarPosition).normalize().scale(128));
                if (checkPos.y < getGroundHeight(radarOwner)) {
                    continue;
                }
            }
            detectedEntities.add(entity);
            if (entity instanceof TargetObstruction targetObstruction) {
                targetObstructions.add(targetObstruction);
            }
        }
        // 干扰物
        detectedEntities.removeIf(target -> {
            if (!(target instanceof TargetObstruction)) {
                long nearby = targetObstructions.stream().filter(ob -> ((Entity) ob).distanceTo(target) < 16).count();
                int weight = rcsWeight(radarOwner, target);
                int totalWeight = weight + (int) nearby;
                if (totalWeight == 0) {
                    return false;
                }
                int randomIndex = ThreadLocalRandom.current().nextInt(totalWeight);
                return randomIndex >= weight;
            }
            return false;
        });
        return detectedEntities;
    }

    private static int getGroundHeight(Entity radarOwner) {
        Level level = radarOwner.level();
        if (radarOwner instanceof AmmoEntity && !level.isClientSide()) {
            var pos = radarOwner.chunkPosition();
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            return chunk == null ? level.getMinBuildHeight()
                    : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, radarOwner.getBlockX(), radarOwner.getBlockZ()) + 1;
        }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, radarOwner.getBlockX(), radarOwner.getBlockZ());
    }

    /**
     * 目标与武器站指向的夹角（度），不可锁定时返回正无穷
     */
    public static double lockAngle(RadarUnit radarUnit, Vec3 radarPosition, WeaponUnit weaponUnit, Entity entity) {
        float rcs = entity instanceof AbstractVehicle vehicle ? vehicle.physicsEngine.physicsInfo.radarCrossSection : 1;
        double maxScanDistanceSqr = radarUnit.getMaxScanDistance() * radarUnit.getMaxScanDistance();
        // 基础校验
        if (entity == Minecraft.getInstance().gameRenderer.getMainCamera().getEntity()
                || entity.getVehicle() != null
                || entity == radarUnit.getVehicle()
                || !entity.isAlive()
                || entity.isSpectator()
                || entity.getBoundingBox().getSize() < 1
                || entity.position().distanceToSqr(radarPosition) > maxScanDistanceSqr * rcs * rcs) {
            return Double.POSITIVE_INFINITY;
        }
        Vec3 vLock = entity.getBoundingBox().getCenter().subtract(weaponUnit.worldPivotPosition());
        return Math.toDegrees(VectorUtil.angleBetween(vLock, weaponUnit.worldVec()));
    }

    public static Entity findTarget(RadarUnit radarUnit, float fov, WeaponUnit weaponUnit) {
        if (radarUnit == null) {
            return null;
        }
        Entity bestEntity = null;
        double minDegree = Double.MAX_VALUE;
        Vec3 radarPosition = radarUnit.worldRadarPosition();
        // 雷达已探测目标
        for (RadarUnit.DetectedObject detectedObject : radarUnit.getDetectedEntities().values()) {
            Entity entity = detectedObject.entity;
            double degree = lockAngle(radarUnit, radarPosition, weaponUnit, entity);
            if (degree <= fov && degree < minDegree) {
                minDegree = degree;
                bestEntity = entity;
            }
        }
        return bestEntity;
    }

    public static List<Entity> getClientLevelEntities(Entity radarOwner, AABB scanBox) {
        List<Entity> entities = new ArrayList<>();
        HashSet<Integer> entityIds = new HashSet<>();
        radarOwner.level().getEntities(radarOwner, scanBox).forEach(entity -> {
            entities.add(entity);
            entityIds.add(entity.getId());
        });
        entities.addAll(LocalVehiclePlayer.instance.serverEntities.values().stream()
                .filter(serverEntity -> !entityIds.contains(serverEntity.entity.getId()))
                .map(serverEntity -> serverEntity.entity)
                .toList());
        return entities;
    }

    public static int rcsWeight(Entity radarEntity, Entity target) {
        double v39 = Math.abs(target.getDeltaMovement().dot(target.position().subtract(radarEntity.position()).normalize()));
        float rcs = 1;
        if (target instanceof AbstractVehicle vehicle) {
            rcs = vehicle.physicsEngine.physicsInfo.radarCrossSection;
        }
        // y = ln(1 + speed * rcs) * scale
        return (int) (Math.log1p(v39 * rcs) * 1000);
    }

    public record Info(String id, String type, boolean active, float maxDistance, float minAzimuth, float maxAzimuth,
                       float azimuth, float elevation, float scanSectorAngle, Target targets) {

        public record Target(int targetId, float azimuth, float elevation, double distance, double closingSpeed,
                             boolean allied, boolean missile, boolean locked, boolean weaponLocked, boolean lockable,
                             ScriptVec3 position, Target next) {}

        public Target lockedTarget() {
            for (Target target = targets; target != null; target = target.next()) {
                if (target.locked()) {
                    return target;
                }
            }
            return null;
        }

        public static Info of(AbstractVehicle vehicle, String partId, float partialTick) {
            LocalVehiclePlayer local = LocalVehiclePlayer.instance;
            if (local == null || local.vehicle != vehicle) {
                return null;
            }
            Player player = local.getPlayer();
            if (player == null) {
                return null;
            }
            WeaponUnit weaponUnit = local.getWeaponUnit();
            if (weaponUnit == null || weaponUnit.getVehicle() != vehicle) {
                return null;
            }
            for (RadarUnit radar : weaponUnit.getRadarUnits()) {
                if (radar.isUiHide() || (partId != null && !partId.equals(radar.getId()))) {
                    continue;
                }
                boolean active = radar.isOn() && vehicle.hasPower() && !radar.isDestroyed() && !radar.isDetached();
                boolean fullCircle = radar.getYRotMax() - radar.getYRotMin() >= 360;
                Target targets = active ? collectTargets(radar, weaponUnit, player.getTeam(), partialTick) : null;
                return new Info(radar.getId(), radar.getRadarType(), active, radar.getMaxScanDistance(),
                        fullCircle ? -180 : radar.getYRotMin(), fullCircle ? 180 : radar.getYRotMax(),
                        Mth.wrapDegrees(radar.getViewYRot(partialTick)), -radar.getViewXRot(partialTick),
                        radar.getScanSectorAngle(), targets);
            }
            return null;
        }

        private static Target collectTargets(RadarUnit radar, WeaponUnit weaponUnit, Team playerTeam, float partialTick) {
            Vec3 origin = radar.worldRadarPosition();
            AbstractVehicle vehicle = weaponUnit.getVehicle();
            Entity locked = radar.getLockedEntity();
            boolean radarControl = radar == weaponUnit.getMainRadarUnit()
                    && weaponUnit.getFireControlSensorType() == WeaponUnitData.FireControlSensorType.RF;
            Entity weaponLocked = radarControl ? weaponUnit.getLockedEntity() : null;
            Target targets = null;
            for (RadarUnit.DetectedObject detection : radar.getDetectedEntities().values()) {
                Entity target = detection.entity;
                boolean radarLock = locked != null && locked.getId() == target.getId();
                boolean weaponLock = weaponLocked != null && weaponLocked.getId() == target.getId();
                boolean lockable = radarControl && lockAngle(radar, origin, weaponUnit, target) <= radar.getScanSectorAngle();
                Vec3 position = radarLock || weaponLock
                        ? VectorUtil.interpolatedCenter(target, partialTick)
                        : detection.detectedPosition;
                Vec3 offset = position.subtract(origin);
                Vec2 rot = radar.worldVecToLocalRot(offset);
                double approachRate = VectorUtil.approachRate(vehicle, target);
                Team team = target.getTeam();
                targets = new Target(target.getId(), rot.y, -rot.x, offset.length(), approachRate,
                        team != null && team.isAlliedTo(playerTeam), target instanceof MissileEntity,
                        radarLock, weaponLock, lockable, ScriptVec3.of(position), targets);
            }
            return targets;
        }

    }

}

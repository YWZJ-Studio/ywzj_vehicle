package org.ywzj.vehicle.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;
import org.ywzj.vehicle.all.AllParticleTypes;
import org.ywzj.vehicle.client.particle.WingVortexParticle;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.particle.DustSmokeOption;
import org.ywzj.vehicle.particle.SmokeCloudOption;
import org.ywzj.vehicle.particle.TrackDustOption;
import org.ywzj.vehicle.vehicle.structure.OBB;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeGroup;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.function.Function;

public final class ParticleUtil {

    private static final DustParticleOptions WHITE_DUST = new DustParticleOptions(new Vector3f(1.0F, 1.0F, 1.0F), 3.0F);

    public static void spawnWaterSurfaceBubbles(Level level, RandomSource random, VehicleCubeOBB mainCubeOBB) {
        OBB obb = mainCubeOBB.obb();
        AABB bounds = OBB.toAABB(java.util.List.of(obb));
        Vector3f[] axes = obb.getAxes();
        Vector3f extents = obb.extents();
        int minY = Mth.floor(bounds.minY);
        int maxY = Mth.floor(bounds.maxY);
        int surfaceSearchMaxY = maxY + 8;
        int spawned = 0;
        float margin = 0.12f;
        for (int side = 0; side < 4 && spawned < 32; side++) {
            for (int sample = 0; sample < 8 && spawned < 32; sample++) {
                float along = ((sample + 0.5f) / 8 - 0.5f) * 2;
                float localX;
                float localZ;
                if (side == 0 || side == 1) {
                    localX = side == 0 ? extents.x + margin : -extents.x - margin;
                    localZ = along * extents.z;
                } else {
                    localX = along * extents.x;
                    localZ = side == 2 ? extents.z + margin : -extents.z - margin;
                }
                Vector3f worldPoint = obb.localToWorld(new Vector3f(localX, 0, localZ), axes);
                BlockPos column = BlockPos.containing(worldPoint.x, worldPoint.y, worldPoint.z);
                for (int y = surfaceSearchMaxY; y >= minY; y--) {
                    BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
                    FluidState fluidState = level.getFluidState(pos);
                    if (!fluidState.is(FluidTags.WATER)) {
                        continue;
                    }
                    double surfaceY = y + fluidState.getHeight(level, pos);
                    if (surfaceY < bounds.minY) {
                        continue;
                    }
                    double spawnY = Math.min(worldPoint.y, surfaceY - 0.08);
                    spawnY = Math.max(spawnY, bounds.minY + 0.05);
                    level.addParticle(ParticleTypes.BUBBLE,
                            worldPoint.x, spawnY, worldPoint.z,
                            0, 0.025 + random.nextDouble() * 0.02, 0);
                    spawned++;
                    break;
                }
            }
        }
    }

    public static void spawnEngineSmoke(AbstractVehicle vehicle, Vec3 velocity,
                                        int count, int lifetime, float startSize, float endSize) {
        Level level = vehicle.level();
        Vec3 movement = vehicle.position().subtract(vehicle.position(0));
        for (var particle : vehicle.energyInfo.engineParticleOffsets) {
            Vec3 offset = particle.offset();
            if (particle.bone() != null) {
                VehicleCubeGroup group = vehicle.engineParticleGroups.get(particle.bone());
                if (group == null) {
                    continue;
                }
                offset = group.globalTransform(offset, true).offset();
            }
            Vec3 smokePosition = vehicle.relativeRotPos(vehicle.position().add(offset), false).subtract(movement);
            for (int i = 0; i < count; i++) {
                level.addParticle(new SmokeCloudOption(0.3f, 0.3f, 0.3f,
                                0.0f, 0.0f, 0.0f, 0.7f,
                                lifetime, startSize, endSize, 0.005f), true,
                        smokePosition.x, smokePosition.y, smokePosition.z,
                        velocity.x + (level.random.nextDouble() - 0.5) * 0.05,
                        velocity.y + (level.random.nextDouble() - 0.5) * 0.05,
                        velocity.z + (level.random.nextDouble() - 0.5) * 0.05);
            }
        }
    }

    public static void spawnTracks(Level level, float trackSize, float yaw, Vec3... positions) {
        for (Vec3 position : positions) {
            var surfaceY = EntityUtil.blockSurfaceY(level, position, 0.25);
            if (surfaceY.isPresent()) {
                level.addParticle(AllParticleTypes.TRACK.get(), true, position.x, surfaceY.getAsDouble() + 0.001, position.z,
                        trackSize, yaw, 0);
            }
        }
    }

    public static void spawnSuspensionTracks(AbstractVehicle vehicle) {
        double rearRowZ = vehicle.getSuspensionUnits().stream()
                .filter(suspension -> suspension.getStructureGroup() != null
                        && !suspension.getPartCubeOBBs().isEmpty())
                .mapToDouble(suspension -> suspension.getPivotOffset().z)
                .min().orElse(Double.NEGATIVE_INFINITY);
        for (var suspension : vehicle.getSuspensionUnits()) {
            if (suspension.getPivotOffset().z > rearRowZ + 1.0 / 16 || !suspension.isGrounded()) {
                continue;
            }
            for (VehicleCubeOBB cube : suspension.getPartCubeOBBs()) {
                var transform = cube.group.globalTransform();
                Vector3f forward = transform.rotation().transform(new Vector3f(0, 0, 1));
                double rearZ = forward.z >= 0 ? cube.z : cube.z + cube.depth;
                Vector3f point = transform.rotation().transform(new Vector3f(
                        (float) (cube.x + cube.width / 2), (float) cube.y, (float) rearZ));
                Vec3 position = vehicle.relativeRotPos(vehicle.position()
                        .add(transform.offset()).add(new Vec3(point)), false);
                Vec3 worldForward = vehicle.relativeRotDirection(new Vec3(forward), false);
                float yaw = (float) Math.toDegrees(Math.atan2(-worldForward.x, worldForward.z));
                spawnTracks(vehicle.level(), (float) (cube.width * 0.5 / 2), yaw, position);
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    public static void spawnSuspensionDust(AbstractVehicle vehicle) {
        for (var suspension : vehicle.getSuspensionUnits()) {
            if (!suspension.isGrounded()) {
                continue;
            }
            for (VehicleCubeOBB cube : suspension.getPartCubeOBBs()) {
                var transform = cube.group.globalTransform();
                Vector3f forward = transform.rotation().transform(new Vector3f(0, 0, 1));
                double rearZ = forward.z >= 0 ? cube.z : cube.z + cube.depth;
                int count = Mth.clamp(Mth.ceil(cube.depth / 1.5), 1, 8);
                for (int sample = 0; sample < count; sample++) {
                    double z = count > 1
                            ? cube.z + cube.depth * (sample + vehicle.level().random.nextDouble()) / count
                            : rearZ;
                    Vector3f point = transform.rotation().transform(new Vector3f(
                            (float) (cube.x + cube.width / 2), (float) cube.y, (float) z));
                    Vec3 position = vehicle.relativeRotPos(vehicle.position()
                            .add(transform.offset()).add(new Vec3(point)), false);
                    spawnTrackDust(vehicle, position);
                }
            }
        }
    }

    @OnlyIn(Dist.CLIENT)
    public static void spawnTrackDust(AbstractVehicle vehicle, Vec3... positions) {
        Level level = vehicle.level();
        Vec3 movement = vehicle.getDeltaMovement();
        RandomSource random = level.random;
        float speed = (float) Math.min(movement.length(), 0.5);
        for (Vec3 position : positions) {
            var surfaceY = EntityUtil.blockSurfaceY(level, position, 0.25);
            if (surfaceY.isEmpty()) {
                continue;
            }
            double groundY = surfaceY.getAsDouble();
            BlockPos groundPos = BlockPos.containing(position.x, groundY - 0.01, position.z);
            var state = level.getBlockState(groundPos);
            if (state.isAir() || !state.getFluidState().isEmpty()
                    || !level.getFluidState(BlockPos.containing(position.x, groundY + 0.1, position.z)).isEmpty()) {
                continue;
            }
            if (state.is(BlockTags.SAND) || state.is(BlockTags.SNOW)) {
                var sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper()
                        .getBlockModel(state).getParticleIcon();
                int pixel = sprite.getPixelRGBA(0, random.nextInt(sprite.contents().width()),
                        random.nextInt(sprite.contents().height()));
                // ABGR 转 RGB。
                int color = (pixel & 255) << 16 | (pixel & 0xFF00) | (pixel >> 16 & 255);
                float scale = 1 + 7 * speed + (float) Math.random() * 2;
                float gravity = (float) Math.random() * -0.12f;
                float randomX = 2 * (random.nextFloat() - 0.5f);
                float randomY = 2 * (random.nextFloat() - 0.5f);
                float randomZ = 2 * (random.nextFloat() - 0.5f);
                level.addAlwaysVisibleParticle(new TrackDustOption(color, scale, gravity), true,
                        position.x - movement.x * 1.5 + speed * randomX,
                        position.y + 0.2 - movement.y * 1.5 + speed * randomY,
                        position.z - movement.z * 1.5 + speed * randomZ,
                        movement.x, movement.y, movement.z);
            } else {
                float randomX = 2 * (random.nextFloat() - 0.5f);
                float randomY = 2 * (random.nextFloat() - 0.5f);
                float randomZ = 2 * (random.nextFloat() - 0.5f);
                level.addAlwaysVisibleParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true,
                        position.x + 0.2f * randomX, position.y + 0.1 + 0.2f * randomY,
                        position.z + 0.2f * randomZ, 0, 0, 0);
            }
        }
    }

    public static void spawnRotorDownwash(Level level, RandomSource random, BlockPos vehiclePosition, double radius) {
        BlockPos surface = null;
        for (int y = 1; y <= 32; y++) {
            BlockPos checkPosition = vehiclePosition.below(y);
            if (!level.getBlockState(checkPosition).isAir()) {
                surface = checkPosition;
                break;
            }
        }
        if (surface == null) {
            return;
        }
        int pointCount = 8;
        int particleCount = 2;
        for (int i = 0; i < pointCount; i++) {
            for (int j = 0; j < particleCount; j++) {
                double bias = ((2 * Math.PI) / pointCount) * random.nextDouble();
                double angle = (i * 2 * Math.PI) / pointCount;
                double x = surface.getX() + radius * Math.cos(angle + bias) + random.nextDouble() * 0.5;
                double y = surface.getY() + 1.3;
                double z = surface.getZ() + radius * Math.sin(angle + bias) + random.nextDouble() * 0.5;
                level.addParticle(WHITE_DUST, true, x, y, z, 0, 0, 0);
            }
        }
    }

    public static void spawnWingVortices(AbstractVehicle vehicle, Iterable<Vec3> offsets) {
        // 跳过传送或位置校正产生的长线。
        if (vehicle.position(0).distanceToSqr(vehicle.position()) > 32 * 32) {
            return;
        }
        for (Vec3 offset : offsets) {
            Minecraft.getInstance().particleEngine.add(new WingVortexParticle(vehicle, offset));
        }
    }

    public static void spawnAerobaticSmoke(Level level, RandomSource random, Iterable<Vec3> offsets,
                                           Vec3 vehiclePosition, Vec3 previousPosition, Vec3 movement,
                                           Function<Vec3, Vec3> positionTransform,
                                           float red, float green, float blue) {
        Vec3 step = vehiclePosition.subtract(previousPosition);
        int segments = (int) step.length();
        Vec3 direction = step.normalize();
        for (Vec3 offset : offsets) {
            for (int i = 0; i <= segments; i++) {
                Vec3 position = positionTransform.apply(vehiclePosition.add(offset))
                        .subtract(direction.scale(i))
                        .subtract(movement);
                level.addParticle(new SmokeCloudOption(false, red, green, blue, red, green, blue,
                                0.5f, 0.1f, 1200, 0.3f, 5f, 0.01f), true,
                        position.x, position.y, position.z,
                        random.triangle(0, 0.1f),
                        random.triangle(0, 0.1f),
                        random.triangle(0, 0.1f));
            }
        }
    }

    public static void spawnMotorcycleDust(Level level, RandomSource random, Vec3 wheelPosition, Vec3 movement, boolean frontWheel) {
        level.addParticle(new DustSmokeOption(2.5f),
                wheelPosition.x - movement.x,
                wheelPosition.y + 0.1,
                wheelPosition.z - movement.z,
                movement.x * 0.1,
                0.02,
                movement.z * 0.1);
        if (random.nextFloat() < 0.5f) {
            return;
        }
        double horizontalSpeedScale = frontWheel ? 0.1 : 0.25;
        double verticalSpeed = frontWheel ? 0.02 : 0.1;
        level.addParticle(AllParticleTypes.DUST_STONE.get(),
                wheelPosition.x + random.nextDouble() * 0.1 - movement.x,
                wheelPosition.y + 0.1,
                wheelPosition.z + random.nextDouble() * 0.1 - movement.z,
                movement.x * horizontalSpeedScale + random.nextDouble() * 0.1,
                verticalSpeed,
                movement.z * horizontalSpeedScale + random.nextDouble() * 0.1);
    }

    public static void spawnDestroyedVehicleCloud(Level level, Vec3 center, float vehicleRadius, double vehicleHeight) {
        double angle = level.random.nextDouble() * Math.PI * 2;
        float radius = (float) (level.random.nextDouble() * vehicleRadius * 0.3);
        double x = center.x + Math.cos(angle) * radius;
        double y = center.y + (level.random.nextDouble() - 0.5) * Math.max(1, vehicleHeight * 0.25);
        double z = center.z + Math.sin(angle) * radius;
        float heat = level.random.nextFloat();
        float startR = 0.45f + heat * 0.45f;
        float startG = 0.24f + heat * 0.18f;
        float startB = 0.12f + heat * 0.04f;
        float end = 0.06f + heat * 0.08f;
        float size = Math.max(1.5f, vehicleRadius * (0.3f + heat * 0.2f));
        double vx = Math.cos(angle) * (0.1 + level.random.nextDouble() * 0.08);
        double vz = Math.sin(angle) * (0.1 + level.random.nextDouble() * 0.08);
        double vy = vehicleRadius / 30 + level.random.nextDouble() * 0.12;
        level.addParticle(new SmokeCloudOption(startR, startG, startB, end, end, end,
                        (int) (60 + level.random.nextDouble() * 30), size, -0.002f),
                true, x, y, z, vx, vy, vz);
    }

    public static void spawnDestroyedPartCloud(Level level, Vec3 center, double partDepth) {
        double angle = level.random.nextDouble() * Math.PI * 2;
        float radius = (float) (level.random.nextDouble() * partDepth / 2 * 0.5);
        double x = center.x + Math.cos(angle) * radius;
        double y = center.y + (level.random.nextDouble() - 0.5) * 0.5;
        double z = center.z + Math.sin(angle) * radius;
        float heat = level.random.nextFloat();
        float startR = 0.45f + heat * 0.45f;
        float startG = 0.24f + heat * 0.18f;
        float startB = 0.12f + heat * 0.04f;
        float end = 0.06f + heat * 0.08f;
        double vx = Math.cos(angle) * (0.02 + level.random.nextDouble() * 0.06);
        double vz = Math.sin(angle) * (0.02 + level.random.nextDouble() * 0.06);
        double vy = 0.05 + level.random.nextDouble() * 0.12;
        level.addParticle(new SmokeCloudOption(startR, startG, startB, end, end, end,
                        (int) (40 + level.random.nextDouble() * 20), radius + heat, -0.002f),
                true, x, y, z, vx, vy, vz);
    }

    public static void spawnWreckageSmoke(Level level, AABB boundingBox, int count) {
        for (int i = 0; i < count; i++) {
            double x = Mth.nextDouble(RandomSource.create(), boundingBox.minX, boundingBox.maxX);
            double y = Mth.nextDouble(RandomSource.create(), boundingBox.minY, boundingBox.maxY);
            double z = Mth.nextDouble(RandomSource.create(), boundingBox.minZ, boundingBox.maxZ);
            double vx = (level.random.nextDouble() - 0.5D) * 0.02D;
            double vy = level.random.nextDouble() * 0.05D + 0.02D;
            double vz = (level.random.nextDouble() - 0.5D) * 0.02D;
            level.addParticle(ParticleTypes.LARGE_SMOKE, true, x, y, z, vx, vy, vz);
        }
    }

}

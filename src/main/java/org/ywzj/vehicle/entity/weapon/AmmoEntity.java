package org.ywzj.vehicle.entity.weapon;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.AnimationRateLimiter;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.time.AnimationClocks;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.maydaymemory.mae.basic.Pose;
import com.maydaymemory.mae.control.runner.AnimationContext;
import com.maydaymemory.mae.control.runner.AnimationRunner;
import com.maydaymemory.mae.control.runner.PlayingState;
import com.maydaymemory.mae.control.runner.StopState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.ywzj.vehicle.all.AllDamageTypes;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.BaseDisplay;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.particle.BulletHoleOption;
import org.ywzj.vehicle.util.BulletHitResult;
import org.ywzj.vehicle.util.EntityUtil;
import org.ywzj.vehicle.util.VehicleExplosion;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.pojo.Explosion;

import java.util.List;
import java.util.Map;

public abstract class AmmoEntity extends Projectile implements IEntityWithComplexSpawn {

    public AbstractVehicle vehicle;
    private Identifier weaponId;
    public Component name;
    public int life;
    public float headShot;
    public float damage;
    public Explosion explosion;
    private boolean discard;
    protected boolean keepChunkLoaded = false;
    protected boolean triggered;
    private BakedModelInstance modelInstance;
    private AnimationRateLimiter<Pose> animationRateLimiter;
    public Pose lastPose;
    private AnimationRunner animationRunner;

    public AmmoEntity(EntityType<? extends Projectile> pEntityType, Level pLevel, Identifier weaponId) {
        super(pEntityType, pLevel);
        this.weaponId = weaponId;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            triggered = true;
            if (discard) {
                this.discard();
            }
            if (keepChunkLoaded) {
                EntityUtil.keepChunkLoaded(this, this.position());
            }
        }
    }

    protected void tickHit() {
        if (discard) {
            return;
        }
        // 子弹在 tick 起始的位置
        Vec3 startVec = this.position();
        // 子弹在 tick 结束的位置
        Vec3 endVec = startVec.add(this.getDeltaMovement());
        BulletHitResult entityResult = EntityUtil.findEntityOnPath(this, startVec, endVec);
        BlockHitResult blockResult = this.level().clip(new ClipContext(startVec, endVec, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        boolean entityHitFirst = entityResult != null
                && (blockResult.getType() == HitResult.Type.MISS || startVec.distanceToSqr(entityResult.getLocation()) <= startVec.distanceToSqr(blockResult.getLocation()));
        // 实体命中
        if (entityHitFirst && entityResult.getEntity() != vehicle && !vehicle.getPassengers().contains(entityResult.getEntity())) {
            Entity entity = entityResult.getEntity();
            Entity owner = this.getOwner();
            // 伤害实体
            boolean headshot = entityResult.isHeadshot();
            DamageSource source = AllDamageTypes.Sources.bullet(level().registryAccess(), this, owner, entityResult.getLocation());
            EntityUtil.hurt(source, entity, headshot ? damage * this.headShot : damage);
            if (entity instanceof LivingEntity livingEntity) {
                livingEntity.setInvulnerableTime(0);
            }
            if (explosion != null && explosion.explode) {
                VehicleExplosion vehicleExplosion = new VehicleExplosion(level(), owner, this, entityResult.getLocation(), explosion.radius, explosion.damage, explosion.destroyBlock);
                vehicleExplosion.explode();
            }
            discard = true;
            return;
        }
        // 实体近炸
        if (explosion != null && explosion.proximityFuze && tickCount > 5 && entityResult == null) {
            AABB detectionBox = this.getBoundingBox().inflate(explosion.proximityRadius)
                    .move(getLookAngle().normalize().scale(-explosion.proximityRadius));
            List<Entity> nearbyEntities = this.level().getEntities(this, detectionBox,
                    entity -> entity != vehicle && !vehicle.getPassengers().contains(entity));
            if (!nearbyEntities.isEmpty() && explosion != null) {
                VehicleExplosion vehicleExplosion = new VehicleExplosion(level(), this.getOwner(), this, position(), explosion.radius, explosion.damage, explosion.destroyBlock);
                vehicleExplosion.explode();
                discard = true;
                return;
            }
        }
        // 方块命中
        if (blockResult.getType() != HitResult.Type.MISS) {
            BlockPos hitPos = blockResult.getBlockPos();
            BlockState hitBlock = this.level().getBlockState(hitPos);
            if (this.level() instanceof ServerLevel serverLevel) {
                Vec3 normal = Vec3.atLowerCornerOf(blockResult.getDirection().getUnitVec3i());
                Vec3 loc1 = blockResult.getLocation().add(normal.scale(0.3));
                Vec3 loc2 = blockResult.getLocation().add(normal.scale(0.01));
                BlockParticleOption option = new BlockParticleOption(ParticleTypes.BLOCK, hitBlock);
                for (ServerPlayer player : serverLevel.players()) {
                    if (player.distanceToSqr(loc1) < 128 * 128) {
                        // 方块材质破坏粒子
                        serverLevel.sendParticles(player, option, true, false, loc1.x, loc1.y, loc1.z, 5, 0, 0, 0, 0.1);
                        // 弹孔
                        BulletHoleOption bulletHole = new BulletHoleOption(blockResult.getDirection(), hitPos, 1, 0, 0, getCaliber());
                        serverLevel.sendParticles(player, bulletHole, true, false, loc2.x, loc2.y, loc2.z, 1, 0, 0, 0, 0);
                    }
                }
            }
            // 子弹击中方块时，设置击中方块的位置为子弹的结束位置
            if (explosion != null && explosion.explode) {
                VehicleExplosion vehicleExplosion = new VehicleExplosion(level(), this.getOwner(), this, blockResult.getLocation(), explosion.radius, explosion.damage, explosion.destroyBlock);
                vehicleExplosion.explode();
            }
            discard = true;
        }
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeUtf(name.getString());
        buffer.writeInt(getOwner() == null ? -1 : getOwner().getId());
        buffer.writeIdentifier(weaponId);
        buffer.writeBoolean(triggered);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf additionalData) {
        name = Component.translatable(additionalData.readUtf());
        additionalData.readInt();
        weaponId = additionalData.readIdentifier();
        triggered = additionalData.readBoolean();
        var weaponDisplayOptional = ClientAssetsManager.INSTANCE.getWeaponDisplay(weaponId);
        if (weaponDisplayOptional.isPresent()) {
            BaseDisplay weaponDisplay = weaponDisplayOptional.get();
            if (weaponDisplay.getModel() != null && weaponDisplay.getModel().hasBakedModel()) {
                modelInstance = weaponDisplay.getModel().getBakedModel().createInstance();
                animationRateLimiter = new AnimationRateLimiter<>(AnimationClocks.client(), () -> {
                    double distanceSqr = this.distanceToSqr(LocalVehiclePlayer.instance.getPlayer());
                    if (distanceSqr < 64 * 64) {
                        return AnimationRateLimiter.FPS_120;
                    } else if (distanceSqr < 128 * 128) {
                        return AnimationRateLimiter.FPS_60;
                    } else {
                        return AnimationRateLimiter.FPS_30;
                    }
                });
            }
            Map<String, BedrockAnimation> animations = weaponDisplay.getAnimations();
            if (!animations.isEmpty()) {
                BedrockAnimation animation = animations.values().iterator().next();
                AnimationContext animContext = new AnimationContext(animation.getSpecifiedEndTimeS());
                animationRunner = new AnimationRunner(animation, animContext);
                animationRunner.setState(new PlayingState(System::nanoTime, StopState::new));
                if (triggered) {
                    animContext.setProgress(animation.getSpecifiedEndTimeS());
                }
            }
        }
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 1);
    }

    public Identifier getWeaponId() {
        return weaponId;
    }

    public void setWeaponId(Identifier weaponId) {
        this.weaponId = weaponId;
    }

    public float getCaliber() {
        return 5.8f;
    }

    public BakedModelInstance getModelInstance() {
        return modelInstance;
    }

    public AnimationRateLimiter<Pose> getAnimationRateLimiter() {
        return animationRateLimiter;
    }

    public AnimationRunner getAnimationRunner() {
        return animationRunner;
    }

}

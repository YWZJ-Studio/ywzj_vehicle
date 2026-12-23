package org.ywzj.vehicle.mixin.common;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.ywzj.vehicle.api.entity.OBBEntity;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.VehicleManager;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
public class ProjectileUtilMixin {

    private static final String PICK = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;";
    private static final String PROJECTILE = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;";

    @WrapOperation(
            method = {PICK, PROJECTILE},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;")
    )
    private static List<Entity> wrapGetEntities(Level level, Entity source, AABB box, Predicate<Entity> filter,
                                                Operation<List<Entity>> original) {
        return VehicleManager.addVehicles(level, source, box, filter, original.call(level, source, box, filter));
    }

    @WrapOperation(
            method = PICK,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z")
    )
    private static boolean wrapContains(AABB aabb, Vec3 start, Operation<Boolean> original,
                                        @Local(ordinal = 2) Entity candidate) {
        // OBB.clip 已处理起点在碰撞体内的情况，外包围盒不能单独判定命中。
        return !(candidate instanceof OBBEntity) && original.call(aabb, start);
    }

    @WrapOperation(
            method = {PICK, PROJECTILE},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;"
            )
    )
    private static Optional<Vec3> wrapClip(
            AABB aabb,
            Vec3 start,
            Vec3 end,
            Operation<Optional<Vec3>> original,
            @Local(ordinal = 2) Entity candidate
    ) {
        if (candidate instanceof OBBEntity) {
            return Optional.ofNullable(VectorUtil.closestHitObbPosition(candidate, start, end));
        }
        return original.call(aabb, start, end);
    }

    @Inject(
            method = PROJECTILE,
            at = @At("TAIL"),
            cancellable = true
    )
    private static void onGetEntityHitResult(
            Level pLevel,
            Entity pProjectile,
            Vec3 pStartVec,
            Vec3 pEndVec,
            AABB pBoundingBox,
            Predicate<Entity> pFilter,
            float pInflationAmount,
            CallbackInfoReturnable<EntityHitResult> cir) {
        EntityHitResult original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        Entity entity = original.getEntity();
        if (entity instanceof OBBEntity) {
            EntityHitResult result = null;
            Vec3 closestHitPos = VectorUtil.closestHitObbPosition(entity, pStartVec, pEndVec);
            if (closestHitPos != null) {
                result = new EntityHitResult(original.getEntity(), closestHitPos);
            }
            cir.setReturnValue(result);
        }
    }

}

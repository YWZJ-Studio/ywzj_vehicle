package org.ywzj.vehicle.mixin.common;


import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.ywzj.vehicle.api.entity.KnockBackModifier;
import org.ywzj.vehicle.vehicle.passenger.VehicleSupport;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements KnockBackModifier {

    @Inject(method = "tick", at = @At("HEAD"))
    private void ywzj_vehicle$interpolateSupport(CallbackInfo ci) {
        LivingEntity living = (LivingEntity) (Object) this;
        if (living.level().isClientSide()) {
            VehicleSupport.interpolate(living);
        }
    }

    @Unique
    public double ywzj_vehicle$knockbackStrength;

    @Unique
    public void ywzj_vehicle$resetKnockBackStrength() {
        this.ywzj_vehicle$knockbackStrength = -1.0F;
    }

    @Unique
    public double ywzj_vehicle$getKnockBackStrength() {
        return this.ywzj_vehicle$knockbackStrength;
    }

    @Unique
    public void ywzj_vehicle$setKnockBackStrength(double strength) {
        this.ywzj_vehicle$knockbackStrength = strength;
    }
}

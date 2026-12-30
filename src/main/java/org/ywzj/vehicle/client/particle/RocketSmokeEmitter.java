package org.ywzj.vehicle.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.AmmoDisplay;
import org.ywzj.vehicle.entity.weapon.AmmoEntity;
import org.ywzj.vehicle.entity.weapon.MissileEntity;
import org.ywzj.vehicle.particle.RocketPropulsionSmokeOption;

@OnlyIn(Dist.CLIENT)
public final class RocketSmokeEmitter {

    private final AmmoEntity source;
    private final RocketPropulsionSmokeOption option;
    private final double spacing;
    private final float radiusSqr;
    private final float intensity;
    private final boolean missile;
    private final float coneLength;
    private final float reachSqr;
    final Vec3 color;
    private Vec3 start;
    private Vec3 end;

    public RocketSmokeEmitter(AmmoEntity source, RocketPropulsionSmokeOption option) {
        this.source = source;
        this.option = option;
        missile = source instanceof MissileEntity;
        spacing = option.spacing() * (missile ? 1.5 : 1.0);
        coneLength = missile ? 12 * option.initialSize() : 0;
        var display = ClientAssetsManager.INSTANCE.getWeaponDisplay(source.getWeaponId()).orElse(null);
        if (display != null && display.hasLight()) {
            float radius = display.getLightRadius(source.getCaliber());
            radiusSqr = radius * radius;
            color = display.getLight().color();
            float brightness = (float) Math.max(color.x, Math.max(color.y, color.z));
            intensity = brightness * display.getLight().intensity() / AmmoDisplay.DEFAULT_LIGHT.intensity();
        } else {
            radiusSqr = 0;
            intensity = 0;
            color = Vec3.ZERO;
        }
        reachSqr = Math.max(radiusSqr, coneLength * coneLength);
    }

    public void emit(Vec3 offset) {
        emit(offset, false);
    }

    public void emit(Vec3 offset, boolean launch) {
        start = new Vec3(source.xo, source.yo, source.zo).add(offset
                .xRot(-source.xRotO * Mth.DEG_TO_RAD).yRot(-source.yRotO * Mth.DEG_TO_RAD));
        end = source.position().add(offset
                .xRot(-source.getXRot() * Mth.DEG_TO_RAD).yRot(-source.getYRot() * Mth.DEG_TO_RAD));
        if (start.distanceToSqr(end) > 128 * 128) {
            start = end;
        }
        var engine = Minecraft.getInstance().particleEngine;
        RocketSmokeEmitter nozzle = reachSqr > 0 && !source.isInvisible() ? this : null;
        int count = Math.max(1, Mth.ceil(start.distanceTo(end) / spacing));
        for (int i = 0; i < count; i++) {
            float fraction = (float) i / count;
            Vec3 point = start.lerp(end, fraction);
            var particle = engine.createParticle(option, point.x, point.y, point.z, 0, 0, 0);
            if (particle instanceof RocketPropulsionSmokeParticle puff) {
                puff.attach(nozzle, fraction, missile);
            }
        }
        if (missile && launch) {
            emitLaunch(nozzle);
        }
    }

    private void emitLaunch(RocketSmokeEmitter nozzle) {
        Vec3 exhaust = Vec3.directionFromRotation(source.xRotO, source.yRotO).reverse();
        boolean downward = exhaust.y < -0.1;
        Vec3 direction = downward ? exhaust : new Vec3(0, -1, 0);
        var impact = source.level().clip(new ClipContext(start, start.add(direction.scale(option.range())),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
        if (impact.getType() != HitResult.Type.BLOCK || impact.isInside()) {
            return;
        }
        float caliber = source.getCaliber();
        int dustCount = 3 * Math.max(Mth.clamp(Mth.ceil(caliber / 250f), 3, 16),
                Mth.ceil(6 + 3 * Mth.sqrt(Mth.clamp(caliber / 2250f, 0, 1))));
        double distance = start.distanceTo(impact.getLocation());
        if (!downward || distance <= spacing) {
            RocketPropulsionSmokeParticle.spawnSurface(option, impact, direction, distance, dustCount);
            return;
        }
        int count = Math.min(96, Mth.ceil(distance / spacing));
        int ticks = Mth.ceil(distance / 5);
        var engine = Minecraft.getInstance().particleEngine;
        for (int i = 1; i <= count; i++) {
            var particle = engine.createParticle(option, start.x, start.y, start.z, exhaust.x, exhaust.y, exhaust.z);
            if (particle instanceof RocketPropulsionSmokeParticle puff) {
                puff.attach(nozzle, 0, true);
                puff.launch(start, impact, ticks, (double) i / count, i == count ? dustCount : 0);
            }
        }
    }

    boolean inRange(double x, double y, double z) {
        return start.distanceToSqr(x, y, z) < reachSqr
                && !source.isRemoved() && !source.isInvisible() && source.isLightActive();
    }

    float distanceSqr(double x, double y, double z, float partialTick) {
        double dx = x - Mth.lerp(partialTick, start.x, end.x);
        double dy = y - Mth.lerp(partialTick, start.y, end.y);
        double dz = z - Mth.lerp(partialTick, start.z, end.z);
        return (float) Mth.lengthSquared(dx, dy, dz);
    }

    float coneProgress(float distanceSqr) {
        return distanceSqr >= coneLength * coneLength ? 1 : Mth.sqrt(distanceSqr) / coneLength;
    }

    float glow(float distanceSqr) {
        if (distanceSqr >= radiusSqr) {
            return 0;
        }
        float t = distanceSqr / radiusSqr;
        // 光照衰减公式与 effect_light.fsh 一致
        return Math.min(1f, intensity * (1 - t) * (1 - t) / (1 + 3 * t));
    }

}

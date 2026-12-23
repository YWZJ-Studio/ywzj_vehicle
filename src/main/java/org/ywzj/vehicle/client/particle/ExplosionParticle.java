package org.ywzj.vehicle.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.all.AllParticleTypes;

@OnlyIn(Dist.CLIENT)
public final class ExplosionParticle extends TextureSheetParticle {

    private final SpriteSet sprites;
    private final boolean burst;

    private ExplosionParticle(SimpleParticleType type, SpriteSet sprites, ClientLevel level,
                              double x, double y, double z, double vx, double vy, double vz) {
        super(level, x, y, z);
        this.sprites = sprites;
        xd = vx;
        yd = vy;
        zd = vz;
        hasPhysics = false;
        // 按直角旋转，保持像素对齐。
        roll = oRoll = random.nextInt(4) * Mth.HALF_PI;
        burst = type == AllParticleTypes.EXPLOSION_BURST.get();
        if (burst) {
            quadSize = 1.15f;
            lifetime = 16;
            friction = 0.8f;
        } else {
            quadSize = 1.0f;
            lifetime = 40;
            alpha = 0;
        }
        setSpriteFromAge(sprites);
    }

    public static void spawn(SimpleParticleType type, double x, double y, double z,
                             double vx, double vy, double vz, float size, int life, float gravity) {
        Particle particle = Minecraft.getInstance().particleEngine.createParticle(type, x, y, z, vx, vy, vz);
        if (particle instanceof ExplosionParticle puff) {
            puff.quadSize = size;
            puff.lifetime = life;
            puff.gravity = gravity;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) {
            return;
        }
        setSprite(sprites.get(Math.min(age, lifetime - 1), lifetime - 1));
        float progress = (float) age / lifetime;
        if (burst) {
            alpha = Mth.clamp((1 - progress) / 0.26f, 0, 1);
        } else {
            xd *= 0.88;
            zd *= 0.88;
            alpha = Math.min(age / 4f, 1 - progress);
        }
    }

    @Override
    public int getLightColor(float partialTick) {
        float progress = (age + partialTick) / lifetime;
        if (!burst || progress >= 0.77f) {
            return super.getLightColor(partialTick);
        }
        if (progress <= 0.52f) {
            return LightTexture.FULL_BRIGHT;
        }
        int light = super.getLightColor(partialTick);
        int glow = Math.round(15 * (0.77f - progress) * 4);
        return LightTexture.pack(Math.max(glow, LightTexture.block(light)), Math.max(glow, LightTexture.sky(light)));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new ExplosionParticle(type, sprites, level, x, y, z, vx, vy, vz);
        }
    }

}

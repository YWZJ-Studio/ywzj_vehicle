package org.ywzj.vehicle.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.all.AllParticleTypes;

@OnlyIn(Dist.CLIENT)
public final class MuzzleBlastParticle extends TextureSheetParticle {

    private static final int FLASH_TICKS = 4;
    private final SpriteSet sprites;

    private MuzzleBlastParticle(ClientLevel level, double x, double y, double z,
                                double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        setParticleSpeed(vx, vy, vz);
        roll = oRoll = random.nextInt(4) * Mth.HALF_PI;
        hasPhysics = false;
        friction = 0.8f;
        gravity = -0.04f;
        quadSize = 0.3f;
        lifetime = 10;
        setSpriteFromAge(sprites);
    }

    public static void spawn(Vec3 pos, Vec3 velocity, float scale) {
        Particle particle = Minecraft.getInstance().particleEngine.createParticle(AllParticleTypes.MUZZLE_BLAST.get(),
                pos.x, pos.y, pos.z, velocity.x, velocity.y, velocity.z);
        if (particle instanceof MuzzleBlastParticle blast) {
            blast.quadSize *= scale;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            setSprite(sprites.get(Math.min(age, lifetime - 1), lifetime - 1));
            alpha = (1 - (float) age / lifetime) * (1 - 0.5f * Math.min(1, (float) age / FLASH_TICKS));
        }
    }

    @Override
    public float getQuadSize(float partialTick) {
        float expansion = Math.min(1, (age + partialTick) / FLASH_TICKS);
        return quadSize * Mth.lerp(expansion, 0.6f, 1f);
    }

    @Override
    public int getLightColor(float partialTick) {
        float t = age + partialTick;
        if (t <= 1) {
            return LightTexture.FULL_BRIGHT;
        }
        int light = super.getLightColor(partialTick);
        if (t >= FLASH_TICKS) {
            return light;
        }
        int glow = Math.round(15 * (FLASH_TICKS - t) / (FLASH_TICKS - 1));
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
            return new MuzzleBlastParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }

}

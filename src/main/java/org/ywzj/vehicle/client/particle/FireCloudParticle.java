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
public final class FireCloudParticle extends TextureSheetParticle {

    private final SpriteSet sprites;
    private final boolean mirrored;

    private FireCloudParticle(ClientLevel level, double x, double y, double z,
                              double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        mirrored = random.nextBoolean();
        roll = oRoll = random.nextInt(4) * Mth.HALF_PI;
        setParticleSpeed(vx, vy, vz);
        hasPhysics = false;
        gravity = -0.002f;
        quadSize = 1.5f;
        lifetime = 60;
        alpha = 0;
        setSpriteFromAge(sprites);
    }

    public static void spawn(double x, double y, double z, double vx, double vy, double vz, float size, int life) {
        Particle particle = Minecraft.getInstance().particleEngine.createParticle(
                AllParticleTypes.FIRE_CLOUD.get(), x, y, z, vx, vy, vz);
        if (particle instanceof FireCloudParticle cloud) {
            cloud.quadSize = size;
            cloud.lifetime = life;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) {
            return;
        }
        xd *= 0.88;
        zd *= 0.88;
        setSprite(sprites.get(Math.min(age, lifetime - 1), lifetime - 1));
        alpha = Math.min(age / 3f, 1 - (float) age / lifetime);
    }

    @Override
    public float getQuadSize(float partialTick) {
        float progress = (age + partialTick) / lifetime;
        return quadSize * (1 + 0.4f * progress);
    }

    @Override
    protected float getU0() {
        return mirrored ? sprite.getU1() : sprite.getU0();
    }

    @Override
    protected float getU1() {
        return mirrored ? sprite.getU0() : sprite.getU1();
    }

    @Override
    public int getLightColor(float partialTick) {
        int light = super.getLightColor(partialTick);
        // 烟团内的火光随余烬熄灭，后半程完全使用环境光。
        float progress = (age + partialTick) / lifetime;
        int glow = Math.round(14 * Math.max(0, 1 - progress * 2));
        return LightTexture.pack(Math.max(glow, LightTexture.block(light)), LightTexture.sky(light));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new FireCloudParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }

}

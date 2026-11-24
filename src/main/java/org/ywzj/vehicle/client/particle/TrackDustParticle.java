package org.ywzj.vehicle.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import org.ywzj.vehicle.particle.TrackDustOption;

// 仅客户端使用。
public class TrackDustParticle extends SingleQuadParticle {

    private final SpriteSet sprites;

    protected TrackDustParticle(ClientLevel level, double x, double y, double z,
                                double vx, double vy, double vz,
                                TrackDustOption option, SpriteSet sprites) {
        super(level, x, y, z, sprites.get(RandomSource.create()));
        this.sprites = sprites;
        setSize(0.4f, 0.4f);
        quadSize *= option.scale();
        lifetime = 70 + random.nextInt(70);
        gravity = option.gravity();
        hasPhysics = false;
        xd = vx;
        yd = vy;
        zd = vz;
        setColor((option.color() >> 16 & 255) / 255f, (option.color() >> 8 & 255) / 255f, (option.color() & 255) / 255f);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            setSprite(sprites.get(Math.min(age / 8 + 1, 8), 8));
        }
        if (age < lifetime && !(alpha <= 0)) {
            alpha = 1f - (float) age / lifetime;
        } else {
            remove();
        }
        xd *= 0.85;
        yd *= 0.85;
        zd *= 0.85;
    }

    @Override
    public int getLightCoords(float partialTick) {
        BlockPos pos = BlockPos.containing(x, y + 1, z);
        return level.isLoaded(pos) ? LightCoordsUtil.getLightCoords(level, pos) : 0;
    }

    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<TrackDustOption> {

        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(TrackDustOption option, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz, RandomSource random) {
            return new TrackDustParticle(level, x, y, z, vx, vy, vz, option, sprites);
        }

    }

}

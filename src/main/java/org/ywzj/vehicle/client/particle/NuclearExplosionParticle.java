package org.ywzj.vehicle.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;
import org.ywzj.vehicle.YwzjVehicle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class NuclearExplosionParticle extends Particle {

    private static final int DURATION_SECONDS = 24;
    private static final Comparator<Puff> BACK_TO_FRONT = Comparator.comparingDouble((Puff p) -> p.depth).reversed();
    private final List<Puff> puffs = new ArrayList<>();
    private final float scale;

    private enum Layer {
        FLASH(0.18f, 1.1f, 1.1f),
        WAVE(0.6f, 1.9f, 2.9f),
        DUST(3, 9, 16),
        STEM(8, 17, 22),
        FIRE(2, 4.5f, 6.2f),
        CROWN(13, 19, DURATION_SECONDS),
        RIM(12, 19, DURATION_SECONDS),
        COLLAR(4.2f, 7, 9);

        final float fadeStart, minLife, maxLife;

        Layer(float fadeStart, float minLife, float maxLife) {
            this.fadeStart = fadeStart;
            this.minLife = minLife;
            this.maxLife = maxLife;
        }
    }

    public NuclearExplosionParticle(ClientLevel level, double x, double y, double z, float radius) {
        super(level, x, y, z);
        lifetime = DURATION_SECONDS * 20;
        scale = 12 + Math.min(radius, 160) * 0.45f;
        // 裁剪范围包含远离爆心的冲击环和升高后的云顶。
        setBoundingBox(getBoundingBox().inflate(scale * 3.5));

        Minecraft minecraft = Minecraft.getInstance();
        TextureAtlas atlas = (TextureAtlas) minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
        TextureAtlasSprite[] clouds = {
                atlas.getSprite(YwzjVehicle.modLocation("nuclear/cloud_0")),
                atlas.getSprite(YwzjVehicle.modLocation("nuclear/cloud_1")),
                atlas.getSprite(YwzjVehicle.modLocation("nuclear/cloud_2"))
        };
        float density = switch (minecraft.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 0.7f;
            case MINIMAL -> 0.45f;
        };
        addLayer(Layer.FLASH, 1, atlas.getSprite(YwzjVehicle.modLocation("nuclear/flash")));
        addLayer(Layer.WAVE, Math.round(96 * density), clouds);
        addLayer(Layer.DUST, Math.round(64 * density), clouds);
        addLayer(Layer.STEM, Math.round(56 * density), clouds);
        addLayer(Layer.FIRE, Math.round(24 * density), atlas.getSprite(YwzjVehicle.modLocation("nuclear/fire")));
        addLayer(Layer.CROWN, Math.round(36 * density), clouds);
        addLayer(Layer.RIM, Math.round(80 * density), clouds);
        addLayer(Layer.COLLAR, Math.round(44 * density), clouds);
    }

    private void addLayer(Layer layer, int count, TextureAtlasSprite... sprites) {
        float phase = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = phase + (i + random.nextFloat() * 0.6f) * Mth.TWO_PI / count;
            // 分层采样烟柱高度，低粒子档也能保持连续。
            float u = layer == Layer.STEM ? (i * 0.618034f) % 1 : random.nextFloat();
            puffs.add(new Puff(layer, sprites[random.nextInt(sprites.length)], angle, u, random));
        }
    }

    @Override
    public void tick() {
        if (++age >= lifetime) {
            remove();
        } else if (age % 20 == 0) {
            puffs.removeIf(p -> age >= p.life * 20);
        }
    }

    private static float easeOut(float t) {
        float remaining = 1 - Mth.clamp(t, 0, 1);
        return 1 - remaining * remaining;
    }

    private static float fade(float t, float start, float end) {
        return Mth.clamp((end - t) / (end - start), 0, 1);
    }

    // 时间用秒，距离用云帽半径。火球、烟柱和云帽共用同一条上升轨迹。
    private void animate(float t, float height, Vector3f look) {
        float burst = 0.12f + 0.88f * easeOut(t / 0.85f);
        float spread = easeOut((t - 0.55f) / 5);
        float drift = t / DURATION_SECONDS;
        float wave = easeOut(t / 2.8f);
        float dust = easeOut(t / 5);
        float base = 0.04f + 0.7f * easeOut((t - 10) / 14);
        float collar = easeOut((t - 1.8f) / 3);
        float ringAspect = 0.31f + Math.abs(look.y) * 0.69f;
        for (Puff p : puffs) {
            float size = 0.8f + 0.4f * p.variation;
            float heat = fade(t, 0.55f, 2.3f + 3.3f * p.variation);
            switch (p.layer) {
                case FLASH -> p.place(0, height, 2.2f * burst, 1);
                case WAVE -> {
                    p.place(wave * (2.65f + p.jitter * 0.045f), 0.045f + wave * 0.06f,
                            (0.06f + wave * 0.19f) * size, 1);
                    p.halfHeight *= ringAspect;
                    p.smoke(1, 0);
                }
                case DUST -> {
                    float distance = easeOut(t / (2 + p.u)) * (0.18f + p.u);
                    p.place(distance, 0.04f + (0.09f + 0.06f * p.jitter) * dust + t * 0.013f,
                            (0.13f * burst + 0.21f * dust) * size, burst);
                    p.smoke(0.62f + 0.14f * p.jitter, heat * 0.35f);
                }
                case STEM -> {
                    // 烟从底部卷入，沿中段收束，上端随云帽向外翻开。
                    float h = (p.u + t * 0.065f) % 1;
                    float waist = 2 * h - 1;
                    float radius = 0.09f + 0.16f * waist * waist + 0.05f * p.jitter;
                    float opacity = Math.min(1, Math.min(h, 1 - h) * 10);
                    p.place(radius * burst, Mth.lerp(h, base, height), (0.20f + radius * 0.4f) * size * burst,
                            opacity * easeOut((t - 0.35f) / 1.4f));
                    p.smoke(0.56f + 0.1f * p.jitter, heat * (0.3f + 0.6f * h));
                }
                case FIRE -> {
                    p.place(burst * (0.36f + 0.51f * spread + 0.13f * p.jitter),
                            height + burst * (0.55f * p.u - 0.31f - 0.27f * spread),
                            (0.45f - 0.21f * spread) * burst * size, 1);
                    float flame = fade(t, 1.35f, 4.6f + p.u);
                    p.green = 0.31f + 0.69f * flame;
                    p.blue = 0.12f + 0.88f * flame * flame;
                }
                case CROWN -> {
                    float r = Mth.sqrt(p.u) * (0.34f + 0.34f * spread + 0.22f * drift);
                    float rise = 0.28f + spread * 0.14f - 0.3f * p.u + 0.1f * p.jitter;
                    p.place(r * burst, height + rise * burst, (0.34f + drift * 0.13f) * size * burst,
                            easeOut((t - 0.55f) / 2.2f));
                    p.smoke(0.91f - 0.2f * p.u + 0.07f * p.jitter, heat * heat);
                }
                case RIM -> {
                    // 环形截面向外翻滚，外沿冷却下沉。
                    float angle = Mth.TWO_PI * p.u - 3.8f * spread - 4 * drift;
                    float roll = 0.10f + 0.12f * spread;
                    float r = 0.32f + 0.41f * spread + 0.26f * drift + roll * Mth.cos(angle);
                    float rise = roll * Mth.sin(angle) - 0.06f + 0.09f * p.jitter;
                    p.place(r * burst, height + rise * burst - drift * p.variation * 0.33f,
                            (0.26f + 0.09f * spread + drift * 0.09f) * size * burst,
                            easeOut((t - 0.65f) / 3.5f));
                    p.smoke(0.66f + rise * 0.8f + 0.08f * p.jitter, heat * heat);
                }
                case COLLAR -> {
                    // 上升气柱周围短暂凝结的薄云环。
                    p.place(0.28f + collar * (0.44f + 0.06f * p.jitter), height * 0.53f + 0.03f * p.jitter,
                            0.20f * size, 0.69f * collar);
                    p.halfHeight *= ringAspect;
                    p.smoke(1, 0);
                }
            }
            p.alpha *= fade(t, p.layer.fadeStart, p.life);
            p.depth = look.dot(p.x, p.y, p.z);
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float t = (age + partialTick) / 20;
        float height = 0.07f + 0.37f * easeOut(t / 0.85f) + 1.55f * easeOut((t - 0.28f) / 6) + 0.58f * t / DURATION_SECONDS;
        animate(t, height, camera.getLookVector());
        BlockPos top = BlockPos.containing(x, y + height * scale, z);
        int light = level.hasChunkAt(top) ? LevelRenderer.getLightColor(level, top)
                : LightTexture.pack(0, level.dimensionType().hasSkyLight() ? 15 : 0);

        // 半透明粒子会写入深度，按相机方向从后向前绘制整朵云。
        puffs.sort(BACK_TO_FRONT);
        Vec3 eye = camera.getPosition();
        float ox = (float) (x - eye.x);
        float oy = (float) (y - eye.y);
        float oz = (float) (z - eye.z);
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        for (Puff p : puffs) {
            if (p.alpha < 0.1f) {
                continue;
            }
            int brightness = LightTexture.pack(Math.max(p.glow, LightTexture.block(light)), Math.max(p.glow, LightTexture.sky(light)));
            for (int i = 0; i < 4; i++) {
                float dx = i < 2 ? -p.width : p.width;
                float dy = i == 0 || i == 3 ? -p.halfHeight : p.halfHeight;
                buffer.vertex(ox + scale * (p.x + left.x * dx + up.x * dy),
                                oy + scale * (p.y + left.y * dx + up.y * dy),
                                oz + scale * (p.z + left.z * dx + up.z * dy))
                        .uv(dx < 0 ? p.sprite.getU1() : p.sprite.getU0(), dy < 0 ? p.sprite.getV1() : p.sprite.getV0())
                        .color(p.red, p.green, p.blue, p.alpha).uv2(brightness).endVertex();
            }
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    private static final class Puff {

        final Layer layer;
        final TextureAtlasSprite sprite;
        final float dirX, dirZ, u, jitter, variation, life;
        float x, y, z, depth, width, halfHeight, alpha;
        float red = 1, green = 1, blue = 1;
        int glow = 15;

        Puff(Layer layer, TextureAtlasSprite sprite, float angle, float u, RandomSource random) {
            this.layer = layer;
            this.sprite = sprite;
            dirX = Mth.cos(angle);
            dirZ = Mth.sin(angle);
            this.u = u;
            jitter = random.nextFloat() * 2 - 1;
            variation = random.nextFloat();
            life = Mth.lerp(random.nextFloat(), layer.minLife, layer.maxLife);
        }

        void place(float radius, float height, float size, float alpha) {
            x = dirX * radius;
            y = height;
            z = dirZ * radius;
            width = halfHeight = size;
            this.alpha = alpha;
        }

        void smoke(float shade, float heat) {
            float hot = Math.min(1, heat * 1.6f);
            red = Mth.lerp(hot, shade, 1);
            green = Mth.lerp(hot, shade * 0.96f, 0.32f + heat * 0.55f);
            blue = Mth.lerp(hot, shade * 0.94f, 0.07f + heat * heat * 0.45f);
            glow = Math.round(hot * 15);
        }

    }

}

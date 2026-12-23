package org.ywzj.vehicle.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;

@OnlyIn(Dist.CLIENT)
public final class ExplosionSplashParticle extends Particle {

    private static final double GRAVITY = 0.055;
    private static final int TRAIL_TICKS = 10;
    private static final int SAMPLES_PER_TICK = 4;

    private final SpriteSet sprites;
    private final Vec3 origin;
    private final float width;
    private final BlockPos.MutableBlockPos lightPos = new BlockPos.MutableBlockPos();
    private int smokeLight;
    private double flightTime;

    private ExplosionSplashParticle(ClientLevel level, double x, double y, double z,
                                    double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        origin = new Vec3(x, y, z);
        setParticleSpeed(vx, vy, vz);
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        width = (float) (0.035 + speed * (0.17 + random.nextFloat() * 0.07));
        flightTime = Mth.clamp(Math.ceil(2 * vy / GRAVITY) + 8, 12, 100);
        lifetime = (int) flightTime + TRAIL_TICKS;
    }

    private double heightAt(double t) {
        return (yd - 0.5 * GRAVITY * t) * t;
    }

    @Override
    public void tick() {
        if (++age > lifetime) {
            remove();
            return;
        }
        if (age > flightTime) {
            return;
        }
        Vec3 from = getPos();
        Vec3 to = origin.add(xd * age, heightAt(age), zd * age);
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        if (hit.getType() != HitResult.Type.MISS) {
            flightTime = age - 1 + from.distanceTo(hit.getLocation()) / Math.max(1.0E-6, from.distanceTo(to));
            lifetime = age + TRAIL_TICKS;
            to = hit.getLocation();
        }
        // 裁剪范围包含尾迹。
        var bounds = getBoundingBox();
        setPos(to.x, to.y, to.z);
        setBoundingBox(bounds.minmax(getBoundingBox().inflate(width * 2)));
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        double now = Math.max(0, age - 1 + partialTick);
        double end = Math.min(now - 0.25, flightTime);
        smokeLight = -1;
        // 按固定时刻采样，避免黑烟跟随火星移动。
        int first = Math.max(0, Mth.ceil((now - TRAIL_TICKS) * SAMPLES_PER_TICK));
        for (int i = first; i <= end * SAMPLES_PER_TICK; i++) {
            double t = (double) i / SAMPLES_PER_TICK;
            float elapsed = (float) (now - t);
            float u = elapsed / TRAIL_TICKS;
            float size = width * (1 + u) * (0.9f + (i * 7 % 13) * 0.017f);
            float drift = width * u * 0.55f;
            int frame = elapsed < 1 ? 1 + (int) (elapsed * 2) : Math.min(7, 3 + (int) ((elapsed - 1) * 0.6f));
            draw(buffer, camera, t, drift, size, 1 - u * u, frame);
        }
        if (now < flightTime) {
            draw(buffer, camera, now, 0, width * 1.5f, 1, 0);
        }
    }

    private int getSmokeLight(double x, double y, double z) {
        int blockX = Mth.floor(x);
        int blockY = Mth.floor(y);
        int blockZ = Mth.floor(z);
        if (smokeLight < 0 || lightPos.getX() != blockX || lightPos.getY() != blockY || lightPos.getZ() != blockZ) {
            lightPos.set(blockX, blockY, blockZ);
            smokeLight = level.hasChunkAt(lightPos) ? LevelRenderer.getLightColor(level, lightPos) : 0;
        }
        return smokeLight;
    }

    private void draw(VertexConsumer buffer, Camera camera, double t, float drift, float size, float alpha, int frame) {
        double x = origin.x + xd * t + drift * Mth.sin((float) t * 4);
        double y = origin.y + heightAt(t) + drift * 1.6f;
        double z = origin.z + zd * t + drift * Mth.cos((float) t * 3);
        int light = frame == 0 ? LightTexture.FULL_BRIGHT : getSmokeLight(x, y, z);
        TextureAtlasSprite sprite = sprites.get(frame, 7);
        Vec3 eye = camera.getPosition();
        float px = (float) (x - eye.x);
        float py = (float) (y - eye.y);
        float pz = (float) (z - eye.z);
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        for (int corner = 0; corner < 4; corner++) {
            float dx = corner < 2 ? -size : size;
            float dy = corner == 0 || corner == 3 ? -size : size;
            buffer.vertex(px + left.x * dx + up.x * dy, py + left.y * dx + up.y * dy, pz + left.z * dx + up.z * dy)
                    .uv(dx < 0 ? sprite.getU1() : sprite.getU0(), dy < 0 ? sprite.getV1() : sprite.getV0())
                    .color(1f, 1f, 1f, alpha).uv2(light).endVertex();
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new ExplosionSplashParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }

}

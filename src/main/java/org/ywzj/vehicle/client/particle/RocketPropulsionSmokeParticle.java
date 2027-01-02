package org.ywzj.vehicle.client.particle;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.particle.RocketPropulsionSmokeOption;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

@OnlyIn(Dist.CLIENT)
public class RocketPropulsionSmokeParticle extends TextureSheetParticle {

    private static final BufferBuilder EMISSION = new BufferBuilder(16384);

    public static final ParticleRenderType RENDER_TYPE = new ParticleRenderType() {

        @Override
        public void begin(BufferBuilder builder, TextureManager textures) {
            PARTICLE_SHEET_TRANSLUCENT.begin(builder, textures);
            RenderSystem.depthMask(false);
            EMISSION.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public void end(Tesselator tesselator) {
            try {
                BufferBuilder buffer = tesselator.getBuilder();
                LocalVehiclePlayer player = LocalVehiclePlayer.instance;
                if (!buffer.isCurrentBatchEmpty() && player != null && player.onVehicle()
                        && player.viewType == LocalVehiclePlayer.ViewType.OPERATOR) {
                    RenderSystem.depthMask(true);
                    buffer.setQuadSorting(RenderSystem.getVertexSorting());
                }
                PARTICLE_SHEET_TRANSLUCENT.end(tesselator);
                var emission = EMISSION.endOrDiscardIfEmpty();
                if (emission != null) {
                    RenderSystem.depthMask(false);
                    RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                            GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
                    BufferUploader.drawWithShader(emission);
                }
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.depthMask(true);
            }
        }

    };

    private static final ImprovedNoise FLOW = new ImprovedNoise(RandomSource.create(0x59A17L));
    private static final float MISSILE_INITIAL_ALPHA = 0.45f;
    private static final float MISSILE_SMOKE_ALPHA = 0.38f;
    private static final float ROCKET_INITIAL_ALPHA = 0.5f;
    private static final float ROCKET_SMOKE_ALPHA = 0.65f;
    private static final int DUST_RISE_TICKS = 4;
    private final RocketPropulsionSmokeOption option;
    private final Vec3 exhaust;
    private Vec3 surfaceNormal;
    private float surfaceBulk;
    private float surfaceAlpha;
    private final Vec3 sideways;
    private final Vec3 upwards;
    private final double flowX, flowY, flowZ;
    private final float windInfluence;
    private float startSize;
    private final float initialSize;
    private final float shade;
    private float rollSpeed;
    private int fadeStart;
    private LaunchJet jet;
    private RocketSmokeEmitter emitter;
    private float releaseTime;
    private boolean missilePlume;
    private int blockLight;

    private record LaunchJet(Vec3 nozzle, Vec3 target, float growth, BlockHitResult impact,
                             int ticks, double fraction, int dustCount) {

        double progress(int age) {
            // 将沿喷流轴线的行程换算为当前烟团到自身终点的进度。
            double remaining = 1 - (double) age / ticks;
            return Math.max(0, 1 - remaining * remaining / fraction);
        }

    }

    protected RocketPropulsionSmokeParticle(ClientLevel level, double x, double y, double z,
                                             double vx, double vy, double vz,
                                             RocketPropulsionSmokeOption option, SpriteSet sprites) {
        super(level, x, y, z);
        this.option = option;
        Vec3 direction = new Vec3(vx, vy, vz);
        Vec3 axis = direction.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : direction.normalize();
        this.exhaust = axis;
        Vec3 reference = Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        this.sideways = axis.cross(reference).normalize();
        this.upwards = axis.cross(sideways).normalize();
        this.startSize = option.initialSize();
        this.initialSize = startSize;
        this.quadSize = initialSize;
        int dispersionTicks = 160 + (int) (Math.min(option.size(), 0.85f) * 160) + random.nextInt(30);
        this.fadeStart = Math.max(option.lingerTicks(), Math.round(40 * option.density()));
        this.lifetime = option.lingerTicks() + Math.round(dispersionTicks * option.density());
        this.hasPhysics = true;
        this.gravity = 0;
        this.friction = 1;
        this.xd = this.yd = this.zd = 0;
        this.shade = 0.95f + random.nextFloat() * 0.04f;
        this.setColor(shade, shade, shade);
        this.alpha = ROCKET_INITIAL_ALPHA * option.density();
        this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
        this.rollSpeed = (random.nextFloat() - 0.5f) * 0.025f;
        this.windInfluence = Mth.lerp(smoothstep((option.size() - 0.227f) / (2.25f - 0.227f)), 0.2f, 0.001f);
        double frequency = 0.16 / (1 + option.size());
        this.flowX = x * frequency;
        this.flowY = y * frequency;
        this.flowZ = z * frequency;
        this.pickSprite(sprites);
    }

    void attach(RocketSmokeEmitter emitter, float releaseFraction, boolean missilePlume) {
        this.emitter = emitter;
        this.releaseTime = releaseFraction;
        this.missilePlume = missilePlume;
        if (missilePlume) {
            this.quadSize = initialSize * 1.25f;
            this.alpha = MISSILE_INITIAL_ALPHA * option.density();
        }
    }

    void launch(Vec3 nozzle, BlockHitResult impact, int ticks, double fraction, int dustCount) {
        // 每团烟只采样一次喷射方向，锥面随距离张开，远处按口径限制宽度。
        Vec3 center = nozzle.lerp(impact.getLocation(), fraction);
        double width = nozzle.distanceTo(center) * 0.16;
        double radius = width / (1 + width / (6 * initialSize));
        Vec3 target = dustCount > 0 ? impact.getLocation() : spreadTarget(center, radius, impact);
        jet = new LaunchJet(nozzle, target, (float) radius * 0.45f, impact, ticks, fraction, dustCount);
        releaseTime = 1 + ticks * (1 - Mth.sqrt((float) fraction));
        int reduction = (int) (option.lingerTicks() * fraction);
        lifetime -= reduction;
        fadeStart = Math.max(40, fadeStart - reduction);
    }

    private Vec3 spreadTarget(Vec3 center, double radius, BlockHitResult impact) {
        // 均匀采样半径，让烟束中心比边缘更密。
        double angle = random.nextDouble() * Mth.TWO_PI;
        Vec3 radial = sideways.scale(Math.cos(angle)).add(upwards.scale(Math.sin(angle)));
        Vec3 target = center.add(radial.scale(radius * random.nextDouble()));
        // 斜射时将下缘截在命中面上，避免烟团钻入地面。
        Vec3 normal = Vec3.atLowerCornerOf(impact.getDirection().getNormal());
        double depth = impact.getLocation().subtract(target).dot(normal);
        return depth > 0 ? target.add(normal.scale(depth)) : target;
    }

    private void tickJet() {
        if (age > jet.ticks) {
            if (jet.dustCount > 0) {
                spawnSurface(option, jet.impact, exhaust, jet.nozzle.distanceTo(jet.impact.getLocation()), jet.dustCount);
            }
            jet = null;
            return;
        }
        double travel = jet.progress(age);
        Vec3 point = jet.nozzle.lerp(jet.target, travel);
        setPos(point.x, point.y, point.z);
        startSize = initialSize + jet.growth * (float) travel;
    }

    private void drift(float maturity) {
        double time = (level.getGameTime() % 1000000L) * 0.002;
        double lateral = FLOW.noise(flowX + time, flowY, flowZ);
        double vertical = FLOW.noise(flowX, flowY - time * 0.7, flowZ + 31.7);
        double drift = maturity * windInfluence;
        double strength = drift * 0.025;
        this.xd = strength * (sideways.x * lateral + upwards.x * vertical) + drift * 0.006;
        this.yd = strength * (sideways.y * lateral + upwards.y * vertical) + drift * 0.004;
        this.zd = strength * (sideways.z * lateral + upwards.z * vertical) + drift * 0.003;
        move(xd, yd, zd);
    }

    @Override
    public void tick() {
        if (surfaceNormal != null) {
            tickSurface();
            return;
        }
        this.xo = x;
        this.yo = y;
        this.zo = z;
        this.oRoll = roll;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        int smokeAge = age;
        float maturity = smoothstep(smokeAge / 45f);
        if (jet != null) {
            tickJet();
        } else {
            drift(maturity);
        }
        float progress = (float) smokeAge / lifetime;
        float expansion = smoothstep((progress - 0.03f) / 0.97f);
        float spread = missilePlume ? 1.25f + 1.55f * (1 - (float) Math.exp(-smokeAge / 12f)) : 1;
        this.quadSize = startSize * Mth.lerp(expansion, spread, missilePlume ? 4 : 3);
        float fade = Mth.clamp((float) (smokeAge - fadeStart) / (lifetime - fadeStart), 0, 1);
        float transition = smoothstep(smokeAge / 24f);
        float smokeAlpha;
        if (missilePlume) {
            smokeAlpha = option.density() * Mth.lerp(transition, MISSILE_INITIAL_ALPHA, MISSILE_SMOKE_ALPHA)
                    * (1 - fade * fade);
        } else {
            smokeAlpha = option.density() * Mth.lerp(transition, ROCKET_INITIAL_ALPHA, ROCKET_SMOKE_ALPHA)
                    * (1 - fade) * (1 - fade);
        }
        this.alpha = smokeAlpha / (1 + 1.5f * smoothstep(progress));
        float color = shade - 0.12f * smoothstep(smokeAge / 35f);
        setColor(color, color, color);
        if (emitter != null && !emitter.inRange(x, y, z)) {
            emitter = null;
        }
        this.roll += rollSpeed * maturity * windInfluence;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float delay = releaseTime - age;
        if (delay >= 1 || partialTick < delay) {
            return;
        }
        float size = quadSize;
        float opacity = alpha;
        float motionTick = partialTick;
        if (surfaceNormal != null) {
            float rise = smoothstep((age + partialTick) / DUST_RISE_TICKS);
            quadSize *= Mth.lerp(rise, 0.45f, 1);
            alpha *= rise;
        } else if (startSize > initialSize) {
            float jetSize = startSize;
            // 首帧从离开喷口的时刻开始插值，烟团的大小和浓度随位置同步变化。
            if (jet != null) {
                if (delay > 0) {
                    motionTick = (partialTick - delay) / (1 - delay);
                }
                float previous = initialSize + jet.growth * (float) jet.progress(age - 1);
                jetSize = Mth.lerp(motionTick, previous, startSize);
                quadSize *= jetSize / startSize;
            }
            alpha *= initialSize / Mth.lerp(0.7f, initialSize, jetSize);
        }
        if (emitter == null) {
            super.render(buffer, camera, motionTick);
        } else {
            float distanceSqr = jet == null ? emitter.distanceSqr(x, y, z, partialTick)
                    : emitter.distanceSqr(Mth.lerp(motionTick, xo, x), Mth.lerp(motionTick, yo, y),
                            Mth.lerp(motionTick, zo, z), partialTick);
            renderLit(buffer, camera, motionTick, distanceSqr);
        }
        quadSize = size;
        alpha = opacity;
    }

    private void renderLit(VertexConsumer buffer, Camera camera, float partialTick, float distanceSqr) {
        float glow = emitter.glow(distanceSqr);
        if (missilePlume) {
            quadSize = Mth.lerp(emitter.coneProgress(distanceSqr), 0.4f * initialSize, quadSize);
        }
        float base = rCol;
        Vec3 color = emitter.color;
        float tint = missilePlume ? 0.22f : 0.1f;
        float brightness = missilePlume ? Math.min(1, glow * 1.8f) : glow;
        float lightLevel = Mth.sqrt(brightness);
        float weight = missilePlume ? lightLevel : brightness;
        blockLight = Math.round(15 * lightLevel);
        setColor(Mth.lerp(weight, base, 1 - tint * (1 - (float) color.x)),
                Mth.lerp(weight, base, 1 - tint * (1 - (float) color.y)),
                Mth.lerp(weight, base, 1 - tint * (1 - (float) color.z)));
        alpha = Math.min(1, alpha * (1 + (missilePlume ? 1.15f : 0.6f) * brightness));
        super.render(buffer, camera, partialTick);
        if (missilePlume && glow > 0.1f && EMISSION.building()) {
            // 按烟团直径衰减亮度，避免重叠过曝
            float energy = 0.24f * glow * glow * initialSize / quadSize;
            setColor(energy * (float) color.x, energy * (float) color.y, energy * (float) color.z);
            alpha = 0.6f;
            quadSize *= 1.8f;
            blockLight = 15;
            super.render(EMISSION, camera, partialTick);
        }
        setColor(base, base, base);
        blockLight = 0;
    }

    @Override
    protected int getLightColor(float partialTick) {
        int ambient = super.getLightColor(partialTick);
        if (blockLight == 0) {
            return ambient;
        }
        int sky = missilePlume ? Math.max(blockLight, LightTexture.sky(ambient)) : LightTexture.sky(ambient);
        return LightTexture.pack(Math.max(blockLight, LightTexture.block(ambient)), sky);
    }

    public static void spawnSurface(RocketPropulsionSmokeOption option, BlockHitResult impact,
                                    Vec3 exhaust, double distance, int count) {
        Vec3 normal = Vec3.atLowerCornerOf(impact.getDirection().getNormal());
        Vec3 position = impact.getLocation().add(normal.scale(0.15));
        for (int i = 0; i < count; i++) {
            Particle particle = Minecraft.getInstance().particleEngine.createParticle(option,
                    position.x, position.y, position.z, exhaust.x, exhaust.y, exhaust.z);
            if (particle instanceof RocketPropulsionSmokeParticle trail) {
                trail.spreadOnSurface(impact, distance);
            }
        }
    }

    private void spreadOnSurface(BlockHitResult impact, double distance) {
        if (impact.isInside()) {
            remove();
            return;
        }
        surfaceNormal = Vec3.atLowerCornerOf(impact.getDirection().getNormal());
        Vec3 position = impact.getLocation().add(surfaceNormal.scale(0.15));
        setPos(position.x, position.y, position.z);
        Vec3 reference = Math.abs(surfaceNormal.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 tangent = surfaceNormal.cross(reference).normalize();
        Vec3 bitangent = surfaceNormal.cross(tangent);
        double angle = random.nextDouble() * Mth.TWO_PI;
        Vec3 radial = tangent.scale(Math.cos(angle)).add(bitangent.scale(Math.sin(angle)));
        float caliber = option.size() * 1000f;
        float caliberCurve = Mth.sqrt(Mth.clamp(caliber / 2250f, 0, 1));
        float scale = Mth.lerp(caliberCurve, 1.2f, 2.5f);
        float largeCaliber = Mth.lerp(caliberCurve, 0.25f, 1f);
        double strength = Mth.clamp(1 - distance / option.range(), 0, 1)
                * Math.max(0, -exhaust.dot(surfaceNormal));
        double speed = 0.55 * (0.12 + 0.15 * scale) * strength * (1 + 1.6 * largeCaliber)
                * (0.7 - 0.45 * largeCaliber + random.nextDouble() * (0.6 + 0.45 * largeCaliber));
        Vec3 downstream = exhaust.subtract(surfaceNormal.scale(exhaust.dot(surfaceNormal)));
        Vec3 drift = radial.add(downstream.scale(0.65)).scale(speed)
                .add(surfaceNormal.scale(0.012 + random.nextDouble() * 0.025));
        float size = Mth.clamp((0.18f + 0.16f * scale) * (float) (0.6 + 0.4 * strength)
                * (1 + 5 * largeCaliber), 0.1f, 4.8f);
        size = smokeSize(size);
        surfaceBulk = Mth.clamp((size - 0.58f) / 0.9f, 0, 1);
        surfaceAlpha = 0.55f + 0.13f * surfaceBulk;
        startSize = size * (0.85f + random.nextFloat() * 0.3f);
        quadSize = startSize;
        age = 0;
        lifetime = 65 + random.nextInt(35) + Math.round(140 * surfaceBulk);
        setSize(0.12f, 0.12f);
        friction = 0.985f + 0.005f * surfaceBulk;
        xd = drift.x;
        yd = drift.y;
        zd = drift.z;
        float color = 0.76f + random.nextFloat() * 0.12f;
        setColor(color, color * 0.97f, color * 0.91f);
        alpha = surfaceAlpha;
        rollSpeed = (random.nextFloat() - 0.5f) * 0.035f;
    }

    private void tickSurface() {
        oRoll = roll;
        xd += surfaceNormal.x * 0.00016;
        yd += surfaceNormal.y * 0.00016;
        zd += surfaceNormal.z * 0.00016;
        super.tick();
        if (removed) {
            return;
        }
        float progress = (float) age / lifetime;
        float expansion = 1 - (1 - progress) * (1 - progress);
        quadSize = startSize * (1 + 2 * expansion);
        alpha = surfaceAlpha * (1 - progress) * (1 - progress * (1 - 0.75f * surfaceBulk))
                / (1 + (1 - 0.4f * surfaceBulk) * expansion);
        roll += rollSpeed;
    }

    private static float smokeSize(float size) {
        return 0.9f * Mth.sqrt(size);
    }

    private static float smoothstep(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return RENDER_TYPE;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<RocketPropulsionSmokeOption> {
        @Override
        public Particle createParticle(RocketPropulsionSmokeOption option, ClientLevel level, double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed) {
            return new RocketPropulsionSmokeParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, option, sprites);
        }
    }

}

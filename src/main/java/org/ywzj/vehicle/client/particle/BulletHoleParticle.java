package org.ywzj.vehicle.client.particle;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.particle.BulletHoleOption;

/**
 * 弹孔贴花粒子：在被命中方块表面渲染方块纹理的小贴片，从曳光颜色渐变到黑色后淡出。
 * 支持绑定到载具模型的骨骼上，跟随骨骼移动和旋转。
 * 参考自TaCZ
 */
// 仅客户端使用。
public class BulletHoleParticle extends SingleQuadParticle {

    private final Direction direction;
    private final BlockPos pos;
    private int uOffset;
    private int vOffset;
    private float textureDensity;
    private AbstractVehicle vehicle;
    private int attachmentBoneIndex = -1;
    private Vec3 offsetFromBone;
    private Quaternionf selfRotation;

    public BulletHoleParticle(ClientLevel level, double x, double y, double z,
                              Direction direction, BlockPos pos, float r, float g, float b, float caliber) {
        super(level, x, y, z, null);
        this.setSprite(getBlockSprite(pos));
        this.direction = direction;
        this.pos = pos;
        this.lifetime = 600 + level.getRandom().nextInt(100);
        this.hasPhysics = false;
        this.gravity = 0.0F;
        this.quadSize = (float) (0.03f * Math.pow(caliber / 5.8f, 0.5f));
        this.rCol = r;
        this.gCol = g;
        this.bCol = b;
        this.alpha = 0.9F;
    }

    public BulletHoleParticle(ClientLevel level, double x, double y, double z,
                              Direction direction, BlockPos pos, float r, float g, float b, float caliber,
                              int entityId, int attachmentBoneIndex, Quaternionf selfRotation, Vec3 attachmentOffset) {
        this(level, x, y, z, direction, pos, r, g, b, caliber);
        if (!(level.getEntity(entityId) instanceof AbstractVehicle vehicle)) {
            this.remove();
            return;
        }
        this.vehicle = vehicle;
        this.attachmentBoneIndex = attachmentBoneIndex;
        this.offsetFromBone = attachmentOffset;
        this.selfRotation = new Quaternionf(selfRotation);
    }

    @Override
    public void remove() {
        this.removed = true;
        if (vehicle != null) {
            vehicle.getBulletHoleParticles().remove(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (vehicle != null) {
            if (!vehicle.isAlive()) {
                this.remove();
            }
        } else if (this.level.getBlockState(this.pos).isAir()) {
            this.remove();
        }
    }

    @Override
    public void extract(QuadParticleRenderState state, Camera camera, float partialTicks) {
        if (vehicle != null) {
            return;
        }
        RenderData data = renderData();
        Vec3 view = camera.position();
        Vector3f offset = new Vector3f(0, 0.01F * getQuadSize(partialTicks), 0).rotate(direction.getRotation());
        Quaternionf rotation = new Quaternionf(direction.getRotation()).rotateX((float) Math.PI / 2);
        state.add(getLayer(), (float) (x - view.x) + offset.x, (float) (y - view.y) + offset.y, (float) (z - view.z) + offset.z,
                rotation.x, rotation.y, rotation.z, rotation.w, getQuadSize(partialTicks), data.u0(), data.u1(), data.v0(), data.v1(),
                ARGB.colorFromFloat(data.alpha(), data.red(), data.green(), data.blue()), data.lightColor());
    }

    public void renderOnVehicle(float partialTicks, PoseStack poseStack, GeometryBufferSource bufferSource, BakedModelInstance modelInstance) {
        if (vehicle == null || offsetFromBone == null) {
            return;
        }
        Matrix4f attachmentTransform = new Matrix4f();
        if (attachmentBoneIndex >= 0) {
            if (modelInstance.getBone(attachmentBoneIndex) == null) {
                return;
            }
            attachmentTransform = modelInstance.getGlobalTransform(attachmentBoneIndex);
        }
        Vector3f localOffset = offsetFromBone.toVector3f();
        localOffset.add(new Vector3f(0.0F, 0.002F, 0.0F).rotate(selfRotation));
        Vector3f[] points = newQuadPoints();
        float scale = this.getQuadSize(partialTicks);
        for (Vector3f point : points) {
            point.rotate(selfRotation);
            point.mul(scale);
            point.add(localOffset);
            point.mulPosition(attachmentTransform);
        }
        VertexConsumer buffer = bufferSource.getBuffer(RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        emitDoubleSidedQuad(buffer, poseStack.last(), points, renderData());
    }

    private static Vector3f[] newQuadPoints() {
        return new Vector3f[]{
                new Vector3f(-1.0F, 0.01F, -1.0F), new Vector3f(-1.0F, 0.01F, 1.0F),
                new Vector3f(1.0F, 0.01F, 1.0F), new Vector3f(1.0F, 0.01F, -1.0F)
        };
    }

    private record RenderData(float u0, float u1, float v0, float v1, float red, float green, float blue, float alpha, int lightColor) {}

    private RenderData renderData() {
        int light = Math.max(15 - this.age / 2, 0);
        int lightColor = LightCoordsUtil.pack(light, light);
        float colorPercent = light / 15.0f;
        float fade = 1.0f - (float) this.age / this.lifetime;
        return new RenderData(getU0(), getU1(), getV0(), getV1(), rCol * colorPercent, gCol * colorPercent,
                bCol * colorPercent, alpha * fade, lightColor);
    }

    private static void emitDoubleSidedQuad(VertexConsumer buffer, Vector3f[] points, RenderData data) {
        vertex(buffer, points[0], data.u1(), data.v1(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[1], data.u1(), data.v0(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[2], data.u0(), data.v0(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[3], data.u0(), data.v1(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[3], data.u0(), data.v1(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[2], data.u0(), data.v0(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[1], data.u1(), data.v0(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        vertex(buffer, points[0], data.u1(), data.v1(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
    }

    private static void emitDoubleSidedQuad(VertexConsumer buffer, PoseStack.Pose pose, Vector3f[] points, RenderData data) {
        for (int[] index : new int[][]{{0, 1, 2, 3}, {3, 2, 1, 0}}) {
            vertex(buffer, pose, points[index[0]], data.u1(), data.v1(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
            vertex(buffer, pose, points[index[1]], data.u1(), data.v0(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
            vertex(buffer, pose, points[index[2]], data.u0(), data.v0(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
            vertex(buffer, pose, points[index[3]], data.u0(), data.v1(), data.red(), data.green(), data.blue(), data.alpha(), data.lightColor());
        }
    }

    private static void vertex(VertexConsumer buffer, Vector3f point,
                               float u, float v, float red, float green, float blue, float alpha, int lightColor) {
        int r = (int) (red * 255);
        int g = (int) (green * 255);
        int b = (int) (blue * 255);
        int a = (int) (alpha * 255);
        buffer.addVertex(point.x(), point.y(), point.z())
                .setUv(u, v)
                .setColor(r, g, b, a)
                .setLight(lightColor);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vector3f point,
                               float u, float v, float red, float green, float blue, float alpha, int lightColor) {
        int r = (int) (red * 255);
        int g = (int) (green * 255);
        int b = (int) (blue * 255);
        int a = (int) (alpha * 255);
        buffer.addVertex(pose.pose(), point.x(), point.y(), point.z())
                .setUv(u, v)
                .setColor(r, g, b, a)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(lightColor)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static TextureAtlasSprite getBlockSprite(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            BlockState state = minecraft.level.getBlockState(pos);
            return minecraft.getModelManager().getBlockStateModelSet().getParticleMaterial(state, minecraft.level, pos).sprite();
        }
        return minecraft.getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.AIR.defaultBlockState()).sprite();
    }

    @Override
    public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN; }

    @Override
    protected void setSprite(TextureAtlasSprite sprite) {
        super.setSprite(sprite);
        uOffset = random.nextInt(16);
        vOffset = random.nextInt(16);
        textureDensity = (sprite.getU1() - sprite.getU0()) / 16.0F;
    }

    @Override
    protected float getU0() { return sprite.getU0() + uOffset * textureDensity; }
    @Override
    protected float getV0() { return sprite.getV0() + vOffset * textureDensity; }
    @Override
    protected float getU1() { return getU0() + textureDensity; }
    @Override
    protected float getV1() { return getV0() + textureDensity; }

    public static class Provider implements ParticleProvider<BulletHoleOption> {
        @Override
        public Particle createParticle(BulletHoleOption option, ClientLevel level, double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed, RandomSource random) {
            if (option.getEntityId() >= 0 && option.isBakedAttachment()) {
                return new BulletHoleParticle(level, x, y, z, option.getDirection(), option.getPos(), option.getR(), option.getG(), option.getB(), option.getCaliber(),
                        option.getEntityId(), option.getAttachmentBoneIndex(), option.getSelfRotation(), option.getBoneOffset());
            }
            return new BulletHoleParticle(level, x, y, z, option.getDirection(), option.getPos(), option.getR(), option.getG(), option.getB(), option.getCaliber());
        }
    }

}

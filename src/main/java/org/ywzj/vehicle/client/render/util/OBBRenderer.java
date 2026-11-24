package org.ywzj.vehicle.client.render.util;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.vehicle.structure.OBB;

import java.util.List;

/**
 * Codes based on @AnECanSaiTin's <a href="https://github.com/AnECanSaiTin/HitboxAPI">HitboxAPI</a>
 **/
public class OBBRenderer {

    public static final OBBRenderer INSTANCE = new OBBRenderer();

    public void render(Vec3 position, List<OBB> obbList, PoseStack poseStack, VertexConsumer buffer, float red, float green, float blue, float alpha) {
        for (OBB obb : obbList) {
            Vector3f center = obb.center();
            Vector3f halfExtents = obb.extents();
            Quaternionf rotation = obb.rotation();
            renderOBB(
                    poseStack, buffer,
                    center.x() - position.x(), center.y() - position.y(), center.z() - position.z(),
                    rotation, halfExtents.x(), halfExtents.y(), halfExtents.z(),
                    red, green, blue, alpha
            );
        }
    }

    public static void renderOBB(PoseStack poseStack, VertexConsumer buffer, double centerX, double centerY, double centerZ, Quaternionf rotation, double halfX, double halfY, double halfZ, float red, float green, float blue, float alpha) {
        poseStack.pushPose();
        poseStack.translate(centerX, centerY, centerZ);
        poseStack.rotate(rotation);
        // 每条边只绘制一次，法线保存线段方向，供新版线条管线展开。
        for (int corner = 0; corner < 8; corner++) {
            for (int axis = 0; axis < 3; axis++) {
                if ((corner & (1 << axis)) != 0) continue;
                float x = (float) ((corner & 1) == 0 ? -halfX : halfX);
                float y = (float) ((corner & 2) == 0 ? -halfY : halfY);
                float z = (float) ((corner & 4) == 0 ? -halfZ : halfZ);
                float endX = axis == 0 ? (float) halfX : x;
                float endY = axis == 1 ? (float) halfY : y;
                float endZ = axis == 2 ? (float) halfZ : z;
                var pose = poseStack.last();
                buffer.addVertex(pose, x, y, z).setColor(red, green, blue, alpha)
                        .setNormal(pose, axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0).setLineWidth(1);
                buffer.addVertex(pose, endX, endY, endZ).setColor(red, green, blue, alpha)
                        .setNormal(pose, axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0).setLineWidth(1);
            }
        }
        poseStack.popPose();
    }

}

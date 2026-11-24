package org.ywzj.vehicle.client.render.entity.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.ywzj.vehicle.all.AllEntities;
import org.ywzj.vehicle.client.render.entity.ModelEntityRenderer;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.VehicleBedrockModel;
import org.ywzj.vehicle.entity.vehicle.custom.DumpTruck;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.PartUnit;
import org.ywzj.vehicle.vehicle.part.RotatableUnit;

import static org.ywzj.vehicle.client.render.animation.util.PoseBlenders.BLENDER;

public class DumpTruckRenderer extends ModelEntityRenderer<DumpTruck> {

    public DumpTruckRenderer(EntityRendererProvider.Context pContext) {
        super(pContext);
    }

    @Override
    public void render(DumpTruck vehicle, float pEntityYaw, float pPartialTick, PoseStack pPoseStack, GeometryBufferSource bufferSource, int pPackedLight) {
        VehicleRender.renderHitbox(vehicle, pPoseStack, bufferSource);
        var display = ClientAssetsManager.INSTANCE.getVehicleDisplay(AllEntities.DUMP_TRUCK.getId()).orElse(null);
        if (display == null || display.getModel() == null) {
            return;
        }
        pPoseStack.pushPose();
        {
            VehicleBedrockModel model = display.getModel();
            BakedModelInstance modelInstance = vehicle.getVehicleModelInstance();

            BoneState wheel1 = modelInstance.getBone("wheel3");
            BoneState wheel2 = modelInstance.getBone("wheel6");
            BoneState wheel3 = modelInstance.getBone("wheel2");
            BoneState wheel4 = modelInstance.getBone("wheel4");
            BoneState wheel5 = modelInstance.getBone("wheel8");
            BoneState wheel6 = modelInstance.getBone("wheel7");
            BoneState control = modelInstance.getBone("control");
            Quaternionf controlO = new Quaternionf(control.rotation);
            BoneState bed = modelInstance.getBone("back");
            BoneState bedDoor = modelInstance.getBone("back_door");
            BoneState lift = modelInstance.getBone("lift");
            BoneState lift2 = modelInstance.getBone("lift2");
            BoneState lift3 = modelInstance.getBone("lift3");

            // 轮子转速
            float vf = vehicle.getEntityData().get(DumpTruck.FORWARD_SPEED);
            float t = (float) (System.currentTimeMillis() - vehicle.lastRenderTime) / 1000 * 20;
            float s = t * vf;
            float l = (float) 20 / 16;
            float r = s / (l * 3.1415f) * 360;
            vehicle.wheelRotation += r;
            vehicle.wheelRotation %= 360;

            // 轮子转向幅度
            float vt = Mth.lerp(pPartialTick, vehicle.turnAngleO, vehicle.turnAngle);
            float turnRotation = vt * 16;

            // 车斗
            float bedXRot = 0;
            PartUnit<?> dumpTruckBed = vehicle.seats.get(0).partUnit.getSubPartUnits().get(0);
            if (dumpTruckBed instanceof RotatableUnit<?> rotatableUnit) {
                bedXRot = Mth.lerp(pPartialTick, rotatableUnit.xRotO, rotatableUnit.getXRot());
            }

            // 应用程序动画
            wheel1.rotation.mul(Axis.YN.rotationDegrees(turnRotation));
            wheel2.rotation.mul(Axis.YN.rotationDegrees(turnRotation));
            control.rotation.mul(Axis.YN.rotationDegrees(turnRotation * 15));
            bed.rotation.mul(Axis.XN.rotationDegrees(bedXRot));
            bedDoor.rotation.mul(Axis.XN.rotationDegrees(-bedXRot * 2));
            lift.rotation.mul(Axis.XN.rotationDegrees(-70 + 65 * (-bedXRot / 45)));
            double a = Math.toRadians(-bedXRot);
            double c = Math.toRadians(180 + bedXRot + 65 * bedXRot / 45);
            float b = (float) (Math.sin(a) * 87 / Math.sin(c));
            float d = (float) (65.46 - b);
            if (d <= 18) {
                lift2.y = 18 - d;
            } else {
                lift2.y = 0;
                lift3.y = 23 - (d - 18);
            }
            wheel1.rotation.mul(Axis.XN.rotationDegrees(vehicle.wheelRotation));
            wheel2.rotation.mul(Axis.XN.rotationDegrees(vehicle.wheelRotation));
            wheel3.rotation.mul(Axis.XN.rotationDegrees(vehicle.wheelRotation));
            wheel4.rotation.mul(Axis.XN.rotationDegrees(vehicle.wheelRotation));
            wheel5.rotation.mul(Axis.XN.rotationDegrees(vehicle.wheelRotation));
            wheel6.rotation.mul(Axis.XN.rotationDegrees(vehicle.wheelRotation));

            int modelLight = pPackedLight;
            if (vehicle.isDestroyed()) {
                int blockLight = (int) (LightCoordsUtil.block(pPackedLight) / 1.5f);
                int skyLight = (int) (LightCoordsUtil.sky(pPackedLight) / 1.5f);
                modelLight = LightCoordsUtil.pack(blockLight, skyLight);
            }

            super.render(vehicle, pEntityYaw, pPartialTick, pPoseStack, bufferSource, pPackedLight);
            VehicleRender.applyVehicleRotation(vehicle, pPartialTick, pPoseStack);

            var animationInstance = vehicle.getAnimationInstance();
            if (animationInstance != null) {
                animationInstance.getContext().setPartialTick(pPartialTick);
                animationInstance.tick();
                modelInstance.applyPose(BLENDER.blend(modelInstance.getPose(), animationInstance.getCurrentPose()));
            }
            // 悬挂接管轮组绘制，车体普通和特殊材质渲染都需要排除这些骨骼。
            var invisibleBones = VehicleRender.applyDetachedPart(vehicle, modelInstance);
            model.renderToBuffer(modelInstance, pPoseStack, bufferSource, display.getTexture(), modelLight);
            model.renderSpecialBones(modelInstance, pPoseStack, bufferSource, display.getTexture(), modelLight, OverlayTexture.NO_OVERLAY, invisibleBones, vehicle == LocalVehiclePlayer.instance.vehicle);
            // 使用已应用程序动画的模型实例，保留轮子的转向和自转。
            for (PartUnit<?> partUnit : vehicle.getPartUnits()) {
                if (!partUnit.isDetached()) {
                    partUnit.render(pPoseStack, bufferSource, modelLight, pPartialTick);
                }
            }
            vehicle.getDecorationUnits().values().forEach(decorationUnit -> decorationUnit.render(pPoseStack, bufferSource, pPackedLight, pPartialTick));
            // 渲染弹孔
            vehicle.getBulletHoleParticles().forEach(bulletHoleParticle -> bulletHoleParticle.renderOnVehicle(pPartialTick, pPoseStack, bufferSource, modelInstance));
            vehicle.lastRenderTime = System.currentTimeMillis();

            modelInstance.applyPose(modelInstance.getBindPose());
            Quaternionf reset = new Quaternionf(0, 0, 0, 1);
            control.rotation.set(controlO);
            lift.rotation.set(reset);
        }
        pPoseStack.popPose();
    }

    @Override
    public Identifier getTextureLocation(DumpTruck pEntity) {
        return null;
    }

}

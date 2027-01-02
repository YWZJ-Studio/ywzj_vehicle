package org.ywzj.vehicle.client.render.animation.context;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.maydaymemory.mae.basic.DummyPose;
import com.maydaymemory.mae.basic.Pose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;
import org.ywzj.vehicle.client.render.animation.util.AnimationHandler;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.context.VehicleContext;
import org.ywzj.vehicle.vehicle.part.SuspensionUnit;
import org.ywzj.vehicle.vehicle.passenger.WarningReceiver;
import org.ywzj.vehicle.vehicle.weapon.seeker.Radar;

import java.util.ArrayList;
import java.util.List;

public class ClientVehicleContext<E extends AbstractVehicle, S extends VehicleContext<?>> extends EntityContext<E, S> {

    private AnimationHandler eventAnimationHandler;
    private CompoundTag lastItems;
    private final List<ItemStack> items = new ArrayList<>();

    public ClientVehicleContext(E entity, S scriptContext) {
        super(entity, scriptContext);
    }

    @Override
    public void tick() {
        super.tick();
        if (eventAnimationHandler != null) {
            eventAnimationHandler.tick(this.events);
        }
    }

    public void setEventAnimationHandler(AnimationHandler eventAnimationHandler) {
        this.eventAnimationHandler = eventAnimationHandler;
        this.eventAnimationHandler.setSoundProcessor(this::processSounds);
    }

    public Pose getEventPose() {
        if (eventAnimationHandler != null) {
            return eventAnimationHandler.evaluate();
        }
        return DummyPose.INSTANCE;
    }

    public boolean isSuspensionGrounded(String partId) {
        return entity.getPartUnit(partId).orElse(null) instanceof SuspensionUnit<?> wheel && wheel.isGrounded();
    }

    public double getLongitudinalSpeed() {
        double yaw = Math.toRadians(entity.getYRot());
        var motion = entity.getDeltaMovement();
        return motion.z * Math.cos(yaw) - motion.x * Math.sin(yaw);
    }

    public double thirdPersonDistance(float cameraXRot) {
        return entity.thirdPersonDistance(cameraXRot);
    }

    public long lastRenderTime() {
        return getEntity().lastRenderTime;
    }

    public void setBoneVisible(String boneName, boolean visible) {
        BakedModelInstance vehicleModelInstance = entity.getVehicleModelInstance();
        BoneState boneState = vehicleModelInstance.getBone(boneName);
        if (boneState != null) {
            boneState.visible = visible;
        }
        BakedModelInstance cabinModelInstance = entity.getCabinModelInstance();
        if (cabinModelInstance != null) {
            boneState = cabinModelInstance.getBone(boneName);
            if (boneState != null) {
                boneState.visible = visible;
            }
        }
    }

    public void setBoneIlluminated(String boneName, boolean illuminated) {
        BakedModelInstance vehicleModelInstance = entity.getVehicleModelInstance();
        BoneState boneState = vehicleModelInstance.getBone(boneName);
        if (boneState != null) {
            boneState.illuminated = illuminated;
        }
        BakedModelInstance cabinModelInstance = entity.getCabinModelInstance();
        if (cabinModelInstance != null) {
            boneState = cabinModelInstance.getBone(boneName);
            if (boneState != null) {
                boneState.illuminated = illuminated;
            }
        }
    }

    // 相对载具原点，偏移单位为格，旋转单位为度。使用掉落物模型，不生成实体。
    public void renderItem(String itemId, double x, double y, double z, float xRot, float yRot, float zRot, float scale) {
        if (renderContext == null) {
            return;
        }
        ResourceLocation id = itemId == null ? null : ResourceLocation.tryParse(itemId);
        if (id != null && ForgeRegistries.ITEMS.containsKey(id)) {
            renderItem(new ItemStack(ForgeRegistries.ITEMS.getValue(id)), x, y, z, xRot, yRot, zRot, scale);
        }
    }

    public void renderItem(int index, double x, double y, double z, float xRot, float yRot, float zRot, float scale) {
        if (renderContext == null) {
            return;
        }
        CompoundTag data = entity.getEntityData().get(AbstractVehicle.ITEMS);
        if (data != lastItems) {
            items.clear();
            for (Tag item : data.getList("Items", Tag.TAG_COMPOUND)) {
                items.add(ItemStack.of((CompoundTag) item));
            }
            lastItems = data;
        }
        if (index >= 0 && index < items.size()) {
            renderItem(items.get(index), x, y, z, xRot, yRot, zRot, scale);
        }
    }

    private void renderItem(ItemStack stack, double x, double y, double z, float xRot, float yRot, float zRot, float scale) {
        if (stack.isEmpty() || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(xRot) || !Float.isFinite(yRot) || !Float.isFinite(zRot) || !Float.isFinite(scale) || scale <= 0) {
            return;
        }
        PoseStack poseStack = renderContext.poseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(x, y, z);
            poseStack.mulPose(new Quaternionf().rotationYXZ((float) Math.toRadians(yRot),
                    (float) Math.toRadians(xRot), (float) Math.toRadians(zRot)));
            poseStack.scale(scale, scale, scale);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND, renderContext.packedLight(),
                    OverlayTexture.NO_OVERLAY, poseStack, renderContext.bufferSource(), entity.level(), entity.getId());
        } finally {
            poseStack.popPose();
        }
    }

    public Radar.Info getRadar() {
        return getRadar(null);
    }

    public Radar.Info getRadar(String partId) {
        return Radar.Info.of(entity, partId, scriptContext.getPartialTick());
    }

    public WarningReceiver.Info getRwr() {
        return entity.warningReceiver == null ? null : entity.warningReceiver.getInfo(scriptContext.getPartialTick());
    }

}

package org.ywzj.vehicle.client.handler;

import com.google.common.reflect.TypeToken;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import org.joml.Quaternionf;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.pojo.PassengerPose;

@EventBusSubscriber(value = Dist.CLIENT)
public class RenderStateHandler {

    public static final ContextKey<PassengerPose> PASSENGER_POSE = new ContextKey<>(YwzjVehicle.modLocation("passenger_pose"));
    public static final ContextKey<PassengerTransform> PASSENGER_TRANSFORM = new ContextKey<>(YwzjVehicle.modLocation("passenger_transform"));

    public record PassengerTransform(Quaternionf rotation, float scale) {}

    @SubscribeEvent
    public static void registerModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>>() {}, (entity, state) -> {
            state.setRenderData(RenderLivingHandler.HIDDEN_PASSENGER, entity.getVehicle() instanceof AbstractVehicle vehicle && vehicle.uav);
            state.setRenderData(PASSENGER_POSE, null);
            state.setRenderData(PASSENGER_TRANSFORM, null);
            if (entity.getRootVehicle() instanceof AbstractVehicle vehicle) {
                float partial = state.partialTick;
                float yaw = Mth.lerp(partial, vehicle.yRotO, vehicle.getYRot());
                float yawDiff = Mth.wrapDegrees(180 + state.bodyRot - yaw);
                Quaternionf rotation = new Quaternionf()
                        .rotateY((float) Math.toRadians(-yaw))
                        .rotateX((float) Math.toRadians(Mth.lerp(partial, vehicle.xRotO, vehicle.getXRot())))
                        .rotateZ((float) Math.toRadians(Mth.lerp(partial, vehicle.zRotO, vehicle.getZRot())))
                        .rotateY((float) Math.toRadians(-yawDiff));
                float scale = 1;
                if (entity.getVehicle() == vehicle) {
                    var part = vehicle.getOwnOperatorUnit(entity);
                    if (part != null) {
                        scale = part.getOwnerRenderScale();
                        if (entity instanceof Player) state.setRenderData(PASSENGER_POSE, part.getPassengerPose());
                    }
                }
                state.setRenderData(PASSENGER_TRANSFORM, new PassengerTransform(rotation, scale));
            }
        });
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                // 降落伞使用滑翔物理，但人物仍保持竖直姿态。
                if (avatar.getItemBySlot(EquipmentSlot.CHEST).is(AllItems.PARACHUTE_PACK.get())) {
                    state.isFallFlying = false;
                }
            }
        });
    }
}

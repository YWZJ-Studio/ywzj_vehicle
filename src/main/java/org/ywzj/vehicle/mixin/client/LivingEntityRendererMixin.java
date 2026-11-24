package org.ywzj.vehicle.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.ywzj.vehicle.client.handler.RenderStateHandler;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {

    @Inject(method = "setupRotations", at = @At("HEAD"), cancellable = true)
    private void setupRotations(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float entityScale, CallbackInfo ci) {
        RenderStateHandler.PassengerTransform transform = state.getRenderData(RenderStateHandler.PASSENGER_TRANSFORM);
        if (transform != null) {
            poseStack.rotate(transform.rotation());
            poseStack.scale(transform.scale(), transform.scale(), transform.scale());
            ci.cancel();
        }
    }
}

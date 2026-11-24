package org.ywzj.vehicle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.ywzj.vehicle.client.shader.ThermalHandler;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    // 热成像需要与世界相同的深度，不能使用仅供三维 HUD 的深度附件。
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"))
    private boolean requireThermalDepth(boolean empty) {
        return empty && !ThermalHandler.isActive();
    }
}

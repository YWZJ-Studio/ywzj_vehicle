package org.ywzj.vehicle.client.shader;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.minecraft.client.renderer.RenderPipelines;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.ywzj.vehicle.YwzjVehicle;

@EventBusSubscriber(modid = YwzjVehicle.MOD_ID, value = Dist.CLIENT)
public class ModShaders {

    public static final RenderPipeline CRT = effect("crt", false);
    public static final RenderPipeline THERMAL = effect("thermal", true);
    public static final RenderPipeline OVERLOAD = effect("overload", false);

    private static RenderPipeline effect(String name, boolean thermal) {
        var layout = BindGroupLayout.builder()
                .withUniform("DiffuseSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("EffectInfo", UniformType.UNIFORM_BUFFER);
        if (thermal) {
            layout.withUniform("ThermalSampler", UniformType.COMBINED_IMAGE_SAMPLER);
        }
        return RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                .withLocation(YwzjVehicle.modLocation("pipeline/" + name))
                .withVertexShader(YwzjVehicle.modLocation("core/vehicle_post"))
                .withFragmentShader(YwzjVehicle.modLocation("core/" + name))
                .withBindGroupLayout(layout.build())
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withCull(false)
                .build();
    }

    @SubscribeEvent
    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(CRT);
        event.registerPipeline(THERMAL);
        event.registerPipeline(OVERLOAD);
    }

}

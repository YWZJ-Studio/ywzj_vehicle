package org.ywzj.vehicle.client.shader;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.ywzj.vehicle.YwzjVehicle;

import java.io.IOException;

@Mod.EventBusSubscriber(value = Dist.CLIENT, modid = YwzjVehicle.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModShaders {

    private static final ResourceLocation CIRCLE_SHADER_LOCATION = YwzjVehicle.modLocation("circle");
    private static ShaderInstance circleShader;
    private static final ResourceLocation OPTICAL_SCOPE_SHADER_LOCATION = YwzjVehicle.modLocation("optical_scope");
    private static ShaderInstance opticalScopeShader;
    private static final ResourceLocation CUSTOM_SCOPE_SHADER_LOCATION = YwzjVehicle.modLocation("custom_scope");
    private static ShaderInstance customScopeShader;

    public static final VertexFormat HUD_CIRCLE = new VertexFormat(
            ImmutableMap.<String, VertexFormatElement>builder()
                    .put("Position", DefaultVertexFormat.ELEMENT_POSITION)
                    .put("Color", DefaultVertexFormat.ELEMENT_COLOR)
                    .put("UV0", DefaultVertexFormat.ELEMENT_UV0)
                    .put("Normal", DefaultVertexFormat.ELEMENT_NORMAL)
                    .build()
    );

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(), CIRCLE_SHADER_LOCATION, HUD_CIRCLE),
                shaderInstance -> circleShader = shaderInstance
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(), OPTICAL_SCOPE_SHADER_LOCATION, DefaultVertexFormat.POSITION_TEX),
                shaderInstance -> opticalScopeShader = shaderInstance
        );
        event.registerShader(
                new ShaderInstance(event.getResourceProvider(), CUSTOM_SCOPE_SHADER_LOCATION, DefaultVertexFormat.POSITION_TEX),
                shaderInstance -> customScopeShader = shaderInstance
        );
    }

    public static ShaderInstance getCircleShader() {
        return circleShader;
    }

    public static ShaderInstance getOpticalScopeShader() {
        return opticalScopeShader;
    }

    public static ShaderInstance getCustomScopeShader() {
        return customScopeShader;
    }

}

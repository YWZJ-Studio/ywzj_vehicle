package org.ywzj.vehicle.client.render;

import com.mojang.renderpearl.api.pipeline.*;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.ywzj.vehicle.YwzjVehicle;

import java.util.function.Function;

@EventBusSubscriber(modid = YwzjVehicle.MOD_ID, value = Dist.CLIENT)
public class ModRenderTypes {

    private static final RenderPipeline MUZZLE_PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
            .withLocation(YwzjVehicle.modLocation("pipeline/muzzle_flash"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1f)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();
    private static final RenderPipeline POLY_MESH_PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(YwzjVehicle.modLocation("pipeline/poly_mesh_transparent"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1f)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withCull(false)
            .build();

    public static final Function<Identifier, RenderType> MUZZLE_FLASH = Util.memoize(location ->
            RenderType.create("ywzj_vehicle:muzzle_flash", RenderSetup.builder(MUZZLE_PIPELINE)
                    .withTexture("Sampler0", location).useOverlay().createRenderSetup()));
    private static final Function<Identifier, RenderType> POLY_MESH_TRANSPARENT = Util.memoize(location ->
            RenderType.create("ywzj_vehicle:poly_mesh_transparent", RenderSetup.builder(POLY_MESH_PIPELINE)
                    .withTexture("Sampler0", location).useOverlay().useLightmap().sortOnUpload().createRenderSetup()));

    @SubscribeEvent
    public static void registerPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(MUZZLE_PIPELINE);
        event.registerPipeline(POLY_MESH_PIPELINE);
    }

    public static RenderType muzzleFlash(Identifier texture) {
        return MUZZLE_FLASH.apply(texture);
    }

    public static RenderType cubeTransparent(Identifier texture) {
        return RenderTypes.entityTranslucent(texture);
    }

    public static RenderType polyMeshTransparent(Identifier texture) {
        return POLY_MESH_TRANSPARENT.apply(texture);
    }

}

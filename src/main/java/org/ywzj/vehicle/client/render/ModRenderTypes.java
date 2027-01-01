package org.ywzj.vehicle.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BiFunction;
import java.util.function.Function;

public class ModRenderTypes extends RenderType {

    public ModRenderTypes(String pName, VertexFormat pFormat, VertexFormat.Mode pMode, int pBufferSize, boolean pAffectsCrumbling, boolean pSortOnUpload, Runnable pSetupState, Runnable pClearState) {
        super(pName, pFormat, pMode, pBufferSize, pAffectsCrumbling, pSortOnUpload, pSetupState, pClearState);
    }

    public static final Function<ResourceLocation, RenderType> MUZZLE_FLASH = Util.memoize((location) -> {
        RenderStateShard.TextureStateShard shard = new RenderStateShard.TextureStateShard(location, false, false);
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setTextureState(shard)
                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                .setTransparencyState(ADDITIVE_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setOverlayState(OVERLAY)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false);
        return RenderType.create("ywzj_vehicle:muzzle_flash",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                true,
                false,
                state);
    });

    private static final BiFunction<ResourceLocation, VertexFormat.Mode, RenderType> AFTERBURNER = Util.memoize((location, mode) -> {
        CompositeState state = CompositeState.builder()
                .setTextureState(new TextureStateShard(location, false, false))
                .setShaderState(RENDERTYPE_EYES_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false);
        return RenderType.create("ywzj_vehicle:afterburner",
                DefaultVertexFormat.NEW_ENTITY,
                mode,
                256,
                false,
                mode == VertexFormat.Mode.QUADS,
                state
        );
    });

    private static final BiFunction<ResourceLocation, VertexFormat.Mode, RenderType> TRANSPARENT = Util.memoize((location, mode) -> {
        CompositeState state = CompositeState.builder()
                .setTextureState(new TextureStateShard(location, false, false))
                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setOverlayState(OVERLAY)
                .setLightmapState(LIGHTMAP)
                .setWriteMaskState(COLOR_DEPTH_WRITE)
                .createCompositeState(true);
        return RenderType.create("ywzj_vehicle:transparent",
                DefaultVertexFormat.NEW_ENTITY,
                mode,
                256,
                true,
                mode == VertexFormat.Mode.QUADS,
                state
        );
    });

    public static RenderType muzzleFlash(ResourceLocation texture) {
        return MUZZLE_FLASH.apply(texture);
    }

    public static RenderType afterburner(ResourceLocation texture, VertexFormat.Mode mode) {
        return AFTERBURNER.apply(texture, mode);
    }

    public static RenderType cubeTransparent(ResourceLocation texture) {
        return TRANSPARENT.apply(texture, VertexFormat.Mode.QUADS);
    }

    public static RenderType polyMeshTransparent(ResourceLocation texture) {
        return TRANSPARENT.apply(texture, VertexFormat.Mode.TRIANGLES);
    }

}

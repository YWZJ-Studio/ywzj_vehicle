package org.ywzj.vehicle.client.shader;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.renderer.MappableRingBuffer;

import java.util.Optional;
import java.util.OptionalDouble;

public class VehiclePostProcessor implements AutoCloseable {

    private TextureTarget source;
    private MappableRingBuffer uniforms;

    public void process(RenderTarget target, RenderPipeline pipeline, RenderTarget thermal, float time, float progress, int type) {
        if (source == null || source.width != target.width || source.height != target.height) {
            if (source != null) source.destroyBuffers();
            source = new TextureTarget("Vehicle post source", target.width, target.height, target.getColorTexture().getFormat(), null);
        }
        if (uniforms == null) {
            uniforms = new MappableRingBuffer(() -> "Vehicle effect uniforms", 130, 32);
        }
        // 先复制场景，避免在同一次绘制中读取正在写入的颜色附件。
        source.copyColorFrom(target);
        try (var view = uniforms.currentBuffer().map(false, true)) {
            Std140Builder.intoBuffer(view.data()).putVec4(time, progress, type, 0).putVec2(target.width, target.height);
        }
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Vehicle post effect", target.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            pass.setUniform("DiffuseSampler", source.getColorTextureView(), sampler);
            pass.setUniform("EffectInfo", uniforms.currentBuffer());
            if (thermal != null) {
                pass.setUniform("ThermalSampler", thermal.getColorTextureView(), sampler);
            }
            pass.draw(3, 1, 0, 0);
        }
        uniforms.rotate();
    }

    @Override
    public void close() {
        if (source != null) {
            source.destroyBuffers();
            source = null;
        }
        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
        }
    }

}

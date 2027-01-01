#version 150

in vec3 Position;
uniform sampler2D Sampler0;
uniform mat4 LightToClip;
uniform vec4 Beam; // 照射距离、水平斜率、垂直斜率、亮度
uniform vec4 Lens;

out vec2 lensCoord;
flat out int isLens;
flat out float lensVisibility;
flat out vec2 lensDepthRange;

void main() {
    isLens = Position.z < 0.0 ? 1 : 0;
    lensVisibility = 1.0;
    lensDepthRange = vec2(0.0);
    lensCoord = Position.xy * 5.0;
    if (isLens == 1) {
        vec4 center = LightToClip[3];
        center.z = Lens.w;
        mat3 axes = transpose(mat3(LightToClip));
        vec2 size = Lens.x * vec2(Lens.z, 1.0) * vec2(length(axes[0]), length(axes[1]));
        float ndcZ = center.z / center.w;
        float lensDepth = ndcZ * 0.5 + 0.5;
        // 用投影深度的局部变化率换算渐隐宽度，避免远处的灯光穿透车身
        vec3 wAxis = vec3(LightToClip[0].w, LightToClip[1].w, LightToClip[2].w);
        float depthPerBlock = 0.5 * length(axes[2] - ndcZ * wAxis) / center.w;
        float fadeWidth = clamp(Lens.x * 0.4, 0.005, 0.04);
        lensDepthRange = vec2(lensDepth - max(depthPerBlock * fadeWidth, 6e-8), lensDepth);
        float visible = 0.0;
        float samples = 0.0;
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec2 ndc = (center.xy + vec2(x, y) * size * 0.8) / center.w;
                if (any(greaterThan(abs(ndc), vec2(1.0)))) {
                    continue;
                }
                float depth = textureLod(Sampler0, ndc * 0.5 + 0.5, 0.0).r;
                visible += smoothstep(lensDepthRange.x, lensDepthRange.y, depth);
                samples += 1.0;
            }
        }
        if (samples > 0.0) lensVisibility = smoothstep(0.0, 0.5, visible / samples);
        gl_Position = center;
        gl_Position.xy += lensCoord * size;
    } else {
        float z = Position.z * Beam.x;
        vec2 radius = vec2(0.68, 0.90) + z * Beam.yz;
        gl_Position = LightToClip * vec4(Position.xy * radius, z, 1.0);
    }
}

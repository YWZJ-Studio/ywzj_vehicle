#version 150

uniform sampler2D Sampler0;
uniform mat4 ClipToLight;
uniform vec3 LightColor;
uniform vec4 Beam;
uniform vec4 Lens;
uniform float Visibility[9];

in vec2 lensCoord;
flat in int isLens;
flat in float lensVisibility;
flat in vec2 lensDepthRange;
out vec4 fragColor;

void main() {
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Sampler0, 0));
    float depth = texture(Sampler0, uv).r;
    if (isLens == 1) {
        if (depth <= lensDepthRange.x) discard;
        float visibility = smoothstep(lensDepthRange.x, lensDepthRange.y, depth);
        float r2 = dot(lensCoord, lensCoord);
        float core = 1.20 * exp(-2.8 * r2);
        float halo = 0.30 * exp(-0.48 * r2) + 0.08 * exp(-0.14 * r2);
        fragColor = vec4(LightColor * ((core + halo) * Lens.y * lensVisibility * visibility), 0.0);
        return;
    }

    // 在车灯局部坐标系中还原可见表面，计入车身的俯仰和侧倾。
    if (depth >= 1.0) discard;
    vec4 local = ClipToLight * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 p = local.xyz / local.w;
    if (p.z <= 0.0 || p.z >= Beam.x) discard;

    vec2 q = p.xy / (vec2(0.68, 0.90) + p.z * Beam.yz);
    // 加宽光束下缘，照亮保险杠前方的路面。
    float falloff = 1.0 - smoothstep(0.0, 1.0, length(q));
    falloff = mix(falloff, sqrt(falloff), 1.0 - smoothstep(-0.75, 0.0, q.y));
    float reach = 1.0 - smoothstep(0.0, 1.0, p.z / Beam.x);
    float tap = clamp(q.x * 4.0 + 4.0, 0.0, 7.999);
    int i = int(tap);
    vec2 limit = vec2(Visibility[i], Visibility[i + 1]);
    vec2 shadow = smoothstep(limit + 0.10, limit + 0.55, vec2(p.z));
    float visible = 1.0 - mix(shadow.x, shadow.y, fract(tap));
    float light = falloff * reach * visible * smoothstep(0.0, 0.6, p.z);
    fragColor = vec4(LightColor * (Beam.w * light), 0.0);
}

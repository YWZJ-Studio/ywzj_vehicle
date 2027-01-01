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

vec2 beamRadius(float z) {
    return vec2(0.68, 0.90) + z * Beam.yz;
}

float attenuation(float x, float z) {
    float tap = clamp(x * 4.0 + 4.0, 0.0, 7.999);
    int i = int(tap);
    vec2 limit = vec2(Visibility[i], Visibility[i + 1]);
    vec2 shadow = smoothstep(limit + 0.10, limit + 0.55, vec2(z));
    float visible = 1.0 - mix(shadow.x, shadow.y, fract(tap));
    return visible * (1.0 - smoothstep(0.0, Beam.x, z)) * smoothstep(0.0, 0.6, z);
}

float airLight(vec3 start, vec3 end) {
    // 终点已由场景深度和光束背面截断，求视线进入光束六个面的最晚时刻
    vec3 ray = end - start;
    vec3 center = vec3(0.0, 0.0, Beam.x * 0.5);
    vec3 extent = vec3(beamRadius(start.z), center.z);
    vec3 growth = vec3(Beam.yz * ray.z, 0.0);
    vec3 entry = max((start - center - extent) / max(growth - ray, vec3(1e-5)),
                     (center - start - extent) / max(growth + ray, vec3(1e-5)));
    float t = max(0.0, max(entry.x, max(entry.y, entry.z)));
    if (t >= 1.0) {
        return 0.0;
    }

    // 按距离衰减将视线分成四个等比区间，避免长射程探照灯漏采灯源附近的散射光
    vec3 pos = mix(start, end, t);
    float ratio = sqrt(sqrt((1.0 + 0.35 * end.z) / (1.0 + 0.35 * pos.z)));
    vec3 stepVec = (end - pos) / ((1.0 + ratio) * (1.0 + ratio * ratio));
    // 每段长度与中点的衰减分母按相同比例变化，四段可以共用一个权重
    float weight = length(stepVec) / (1.0 + 0.35 * (pos.z + 0.5 * stepVec.z));
    float density = 0.0;
    for (int i = 0; i < 4; i++) {
        vec3 p = pos + 0.5 * stepVec;
        vec2 q = p.xy / beamRadius(p.z);
        float core = max(0.0, 1.0 - dot(q, q));
        density += core * core * attenuation(q.x, p.z);
        pos += stepVec;
        stepVec *= ratio;
    }
    // 限制沿光束方向观察时的累积亮度
    float opticalDepth = density * weight;
    return 0.75 * opticalDepth / (1.0 + opticalDepth);
}

void main() {
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Sampler0, 0));
    float depth = texture(Sampler0, uv).r;
    if (isLens == 1) {
        if (depth <= lensDepthRange.x) {
            discard;
        }
        float visibility = smoothstep(lensDepthRange.x, lensDepthRange.y, depth);
        float r2 = dot(lensCoord, lensCoord);
        float core = 1.20 * exp(-2.8 * r2);
        float halo = 0.30 * exp(-0.48 * r2) + 0.08 * exp(-0.14 * r2);
        fragColor = vec4(LightColor * ((core + halo) * Lens.y * lensVisibility * visibility), 0.0);
        return;
    }

    // 还原车灯局部坐标中的可见线段，天空背景也能看到空气中的散射光
    float endDepth = min(depth, gl_FragCoord.z);
    vec4 local = ClipToLight * vec4(vec3(uv, endDepth) * 2.0 - 1.0, 1.0);
    vec4 nearPoint = local - ClipToLight[2] * (2.0 * endDepth);
    vec3 p = local.xyz / local.w;
    float light = airLight(nearPoint.xyz / nearPoint.w, p);
    if (depth < gl_FragCoord.z && p.z > 0.0 && p.z < Beam.x) {
        vec2 q = p.xy / beamRadius(p.z);
        // 加宽光束下缘，照亮保险杠前方的路面
        float falloff = 1.0 - smoothstep(0.0, 1.0, length(q));
        falloff = mix(falloff, sqrt(falloff), 1.0 - smoothstep(-0.75, 0.0, q.y));
        light += falloff * attenuation(q.x, p.z);
    }
    fragColor = vec4(LightColor * (Beam.w * light), 0.0);
}

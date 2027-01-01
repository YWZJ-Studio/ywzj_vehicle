#version 150

uniform sampler2D Sampler0;
uniform mat4 ClipToWorld;
flat in vec4 emitter;
flat in vec3 halfU;
flat in float sourceRadius;
flat in vec3 halfV;
flat in vec3 radiance;
out vec4 fragColor;

vec3 nearestOffset(vec3 p, vec3 axis) {
    return axis * clamp(dot(p, axis) / max(dot(axis, axis), 1e-8), -1.0, 1.0);
}

void main() {
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(Sampler0, 0));
    float depth = texture(Sampler0, uv).r;
    vec4 world = ClipToWorld * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 p = world.xyz / world.w - emitter.xyz;
    vec3 delta = p - nearestOffset(p, halfU) - nearestOffset(p, halfV);
    vec3 normal = cross(dFdx(p), dFdy(p));
    float distanceSq = dot(delta, delta);
    float t = distanceSq / (emitter.w * emitter.w);
    if (depth >= 1.0 || t >= 1.0) {
        discard;
    }

    // 跳过背向光源的表面，避免墙背面被照亮
    float facing = (sourceRadius * length(normal) - dot(normal, delta)) * inversesqrt(max(dot(normal, normal) * distanceSq, 1e-18));
    float falloff = (1.0 - t) * (1.0 - t) / (1.0 + 3.0 * t);
    fragColor = vec4(radiance * falloff * smoothstep(-0.04, 0.24, facing), 0.0);
}

#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 WorldToClip;
uniform mat4 Lights[32];

flat out vec4 emitter;
flat out vec3 halfU;
flat out float sourceRadius;
flat out vec3 halfV;
flat out vec3 radiance;

void main() {
    mat4 light = Lights[int(UV0.x)];
    emitter = light[0];
    halfU = light[1].xyz;
    sourceRadius = light[1].w;
    halfV = light[2].xyz;
    radiance = light[3].rgb * light[3].w;
    vec3 extent = abs(halfU) + abs(halfV) + emitter.w;
    gl_Position = WorldToClip * vec4(emitter.xyz + Position * extent, 1.0);
}

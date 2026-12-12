#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:terrainglobals.glsl>

layout(std140) uniform LodView {
    ivec4 DrawnY;
    mat4 DhProjection;
};

layout(location = 0) in vec3 floorPos;

const float FLOOR_DEPTH = 16.0, MAX_RUN = 128.0;

void main() {
    vec3 dir = normalize(floorPos);
    float run = min(FLOOR_DEPTH / max(-dir.y, 1.0e-3), MAX_RUN);
    vec4 clip = DhProjection * (ModelViewMat * vec4(floorPos + dir * run, 1.0));
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);
}

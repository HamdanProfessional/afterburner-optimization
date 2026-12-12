#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>
#include <minecraft:terrainglobals.glsl>

layout(std140) uniform LodNode {
    ivec4 NodeOrigin;
    ivec4 NodeFlags;
};

layout(std140) uniform LodView {
    ivec4 DrawnY;
    mat4 DhProjection;
};

layout(location = 0) in uint Position;
layout(location = 1) in vec4 Color;

layout(location = 0) out vec3 floorPos;

void main() {
    uint xzFace = Position & 131071u;
    vec3 voxel = vec3(float(xzFace / 6u % 129u), float(Position >> 20), float(xzFace / 774u));
    floorPos = vec3(NodeOrigin.xyz - CameraBlockPos) + voxel * float(NodeOrigin.w) + CameraOffset;
    gl_Position = DhProjection * (ModelViewMat * vec4(floorPos, 1.0));
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_Position.z = (gl_Position.z + gl_Position.w) * 0.5;
#endif
}

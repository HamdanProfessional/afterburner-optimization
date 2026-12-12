#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>
#include <minecraft:terrainglobals.glsl>

layout(std140) uniform LodNode {
    ivec4 NodeOrigin;
    ivec4 NodeFlags;
};

layout(std140) uniform LodView {
    ivec4 DrawnY;
};

uniform usamplerBuffer LodMask;
uniform sampler2D Sampler2;

layout(location = 0) in uint Position;
layout(location = 1) in vec4 Color;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec3 lodClip;

const float SHADE[6] = float[](0.5, 1.0, 0.8, 0.8, 0.6, 0.6);
const vec2 INWARD[24] = vec2[](
    vec2(0.5, -0.5), vec2(0.5, 0.5), vec2(-0.5, 0.5), vec2(-0.5, -0.5),
    vec2(0.5, 0.5), vec2(0.5, -0.5), vec2(-0.5, -0.5), vec2(-0.5, 0.5),
    vec2(-0.5, 0.5), vec2(-0.5, 0.5), vec2(0.5, 0.5), vec2(0.5, 0.5),
    vec2(0.5, -0.5), vec2(0.5, -0.5), vec2(-0.5, -0.5), vec2(-0.5, -0.5),
    vec2(0.5, 0.5), vec2(0.5, 0.5), vec2(0.5, -0.5), vec2(0.5, -0.5),
    vec2(-0.5, -0.5), vec2(-0.5, -0.5), vec2(-0.5, 0.5), vec2(-0.5, 0.5)
);

void main() {
    uint xzFace = Position & 131071u;
    int face = int(xzFace % 6u);
    vec3 voxel = vec3(float(xzFace / 6u % 129u), float(Position >> 20), float(xzFace / 774u));
    float scale = float(NodeOrigin.w);

    lodClip = vec3(0.0, -1.0e9, 0.0);
    if (NodeFlags.x != 0) {
        vec2 inside = (voxel.xz + INWARD[face * 4 + (gl_VertexIndex & 3)]) * scale;
        float y = float(NodeOrigin.y) + voxel.y * scale;
        if (face >= 2) {
            lodClip = vec3(inside.x, y, inside.y);
        } else {
            ivec2 chunk = (NodeOrigin.xz + ivec2(floor(inside))) >> 4;
            float lo = float(DrawnY.x), hi = float(DrawnY.y);
            bool hide = texelFetch(LodMask, ((chunk.y & 255) << 8) | (chunk.x & 255)).r != 0u
                    && (face == 0 ? y >= lo && y + scale <= hi : y - scale >= lo && y <= hi);
            if (hide) {
                gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
                sphericalVertexDistance = 0.0;
                cylindricalVertexDistance = 0.0;
                vertexColor = vec4(0.0);
                return;
            }
        }
    }

    vec3 pos = vec3(NodeOrigin.xyz - CameraBlockPos) + voxel * scale + CameraOffset;
    gl_Position = ProjMat * (ModelViewMat * vec4(pos, 1.0));

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    int light = int(round(Color.a * 255.0));
    vertexColor = vec4(Color.rgb * SHADE[face], 1.0) * sample_lightmap(Sampler2, ivec2((light & 15) << 4, (light >> 4) << 4));
}

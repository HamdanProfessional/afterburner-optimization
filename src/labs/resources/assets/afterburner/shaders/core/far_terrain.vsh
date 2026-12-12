#version 150

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform ivec4 NodeOrigin;
uniform ivec4 NodeFlags;
uniform ivec3 CameraBlockPos;
uniform vec3 CameraOffset;
uniform ivec4 DrawnY;
uniform usamplerBuffer LodMask;
uniform sampler2D Sampler2;

in uint Position;
in vec4 Color;

out float vertexDistance;
out vec4 vertexColor;
out vec3 lodClip;

const float SHADE[6] = float[](0.5, 1.0, 0.8, 0.8, 0.6, 0.6);
const vec2 INWARD[24] = vec2[](
    vec2(0.5, -0.5), vec2(0.5, 0.5), vec2(-0.5, 0.5), vec2(-0.5, -0.5),
    vec2(0.5, 0.5), vec2(0.5, -0.5), vec2(-0.5, -0.5), vec2(-0.5, 0.5),
    vec2(-0.5, 0.5), vec2(-0.5, 0.5), vec2(0.5, 0.5), vec2(0.5, 0.5),
    vec2(0.5, -0.5), vec2(0.5, -0.5), vec2(-0.5, -0.5), vec2(-0.5, -0.5),
    vec2(0.5, 0.5), vec2(0.5, 0.5), vec2(0.5, -0.5), vec2(0.5, -0.5),
    vec2(-0.5, -0.5), vec2(-0.5, -0.5), vec2(-0.5, 0.5), vec2(-0.5, 0.5)
);

float fog_distance(vec3 pos, int shape) {
    if (shape == 0) {
        return length(pos);
    }
    return max(length(pos.xz), abs(pos.y));
}

void main() {
    uint xzFace = Position & 131071u;
    int face = int(xzFace % 6u);
    vec3 voxel = vec3(float(xzFace / 6u % 129u), float(Position >> 20u), float(xzFace / 774u));
    float scale = float(NodeOrigin.w);

    lodClip = vec3(0.0, -1.0e9, 0.0);
    if (NodeFlags.x != 0) {
        vec2 inside = (voxel.xz + INWARD[face * 4 + (gl_VertexID & 3)]) * scale;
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
                vertexDistance = 0.0;
                vertexColor = vec4(0.0);
                return;
            }
        }
    }

    vec3 pos = vec3(NodeOrigin.xyz - CameraBlockPos) + voxel * scale + CameraOffset;
    gl_Position = ProjMat * (ModelViewMat * vec4(pos, 1.0));

    vertexDistance = fog_distance(pos, FogShape);
    int light = int(round(Color.a * 255.0));
    vec2 uv = vec2(float((light & 15) << 4), float((light >> 4) << 4));
    vertexColor = vec4(Color.rgb * SHADE[face], 1.0) * texture(Sampler2, clamp(uv / 256.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
}

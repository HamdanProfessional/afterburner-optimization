#version 150

uniform mat4 ModelViewMat;
uniform mat4 DhProjection;
uniform ivec4 NodeOrigin;
uniform ivec3 CameraBlockPos;
uniform vec3 CameraOffset;

in uint Position;
in vec4 Color;

out vec3 floorPos;

void main() {
    uint xzFace = Position & 131071u;
    vec3 voxel = vec3(float(xzFace / 6u % 129u), float(Position >> 20u), float(xzFace / 774u));
    floorPos = vec3(NodeOrigin.xyz - CameraBlockPos) + voxel * float(NodeOrigin.w) + CameraOffset;
    gl_Position = DhProjection * (ModelViewMat * vec4(floorPos, 1.0));
}

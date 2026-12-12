#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Source;

#ifdef NORMAL_DEPTH
const float NORMAL_SLACK = 2.5e-7;
float depthOf(float v) { return 1.0 - v - NORMAL_SLACK; }
#else
float depthOf(float v) { return v; }
#endif

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 last = textureSize(Source, 0) - 1;
    ivec2 s = ivec2(gl_FragCoord.xy) * 2;
    float a = depthOf(texelFetch(Source, min(s, last), 0).r), b = depthOf(texelFetch(Source, min(s + ivec2(1, 0), last), 0).r);
    float c = depthOf(texelFetch(Source, min(s + ivec2(0, 1), last), 0).r), d = depthOf(texelFetch(Source, min(s + ivec2(1, 1), last), 0).r);
    fragColor = vec4(min(min(a, b), min(c, d)), max(max(a, b), max(c, d)), 0.0, 1.0);
}

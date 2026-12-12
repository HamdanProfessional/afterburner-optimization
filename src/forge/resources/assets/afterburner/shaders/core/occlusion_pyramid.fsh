#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Source;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 last = textureSize(Source, 0) - 1;
    ivec2 s = ivec2(gl_FragCoord.xy) * 2;
    vec2 a = texelFetch(Source, min(s, last), 0).rg, b = texelFetch(Source, min(s + ivec2(1, 0), last), 0).rg;
    vec2 c = texelFetch(Source, min(s + ivec2(0, 1), last), 0).rg, d = texelFetch(Source, min(s + ivec2(1, 1), last), 0).rg;
    fragColor = vec4(min(min(a.x, b.x), min(c.x, d.x)), max(max(a.y, b.y), max(c.y, d.y)), 0.0, 1.0);
}

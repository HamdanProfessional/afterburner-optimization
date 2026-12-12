#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform OcclusionInfo {
    mat4 ViewProjection;
    ivec4 Screen;
    ivec4 Counts;
    vec4 Extra;
};

uniform samplerBuffer OcclusionBoxes;
uniform sampler2D Level0;
uniform sampler2D Level1;
uniform sampler2D Level2;
uniform sampler2D Level3;
uniform sampler2D Level4;
uniform sampler2D Level5;
uniform sampler2D Level6;
uniform sampler2D Level7;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float GROW = 1.25;

vec2 fetch(int level, ivec2 p) {
    switch (level) {
        case 0: return texelFetch(Level0, p, 0).rg;
        case 1: return texelFetch(Level1, p, 0).rg;
        case 2: return texelFetch(Level2, p, 0).rg;
        case 3: return texelFetch(Level3, p, 0).rg;
        case 4: return texelFetch(Level4, p, 0).rg;
        case 5: return texelFetch(Level5, p, 0).rg;
        case 6: return texelFetch(Level6, p, 0).rg;
        default: return texelFetch(Level7, p, 0).rg;
    }
}

int check(vec3 lo, vec3 hi, bool whole) {
    vec2 low = vec2(1e30), high = vec2(-1e30);
    float nearest = -1e30;
    for (int i = 0; i < 8; i++) {
        vec4 clip = ViewProjection * vec4((i & 1) != 0 ? hi.x : lo.x, (i & 2) != 0 ? hi.y : lo.y, (i & 4) != 0 ? hi.z : lo.z, 1.0);
        if (clip.w < 1.0) return 0;
        vec3 ndc = clip.xyz / clip.w;
        low = min(low, ndc.xy);
        high = max(high, ndc.xy);
        nearest = max(nearest, Screen.w != 0 ? ndc.z : ndc.z * 0.5 + 0.5);
    }
    ivec2 screen = Screen.xy;
    vec2 size = vec2(screen);
    ivec2 p0 = ivec2(floor((low * 0.5 + 0.5) * size)) - Counts.z;
    ivec2 p1 = ivec2(floor((high * 0.5 + 0.5) * size)) + Counts.z;
    if (whole && (any(lessThan(p0, ivec2(0))) || any(greaterThan(p1, screen - 1)))) return 0;
    p0 = max(p0, ivec2(0));
    p1 = min(p1, screen - 1);
    if (any(greaterThan(p0, p1))) return 0;
    int level = 0;
    while (level < Screen.z - 1 && any(greaterThan((p1 >> (level + 1)) - (p0 >> (level + 1)), ivec2(1)))) level++;
    ivec2 t0 = p0 >> (level + 1), t1 = p1 >> (level + 1);
    if (any(greaterThan(t1 - t0, ivec2(1)))) return 0;
    vec2 a = fetch(level, t0), b = fetch(level, ivec2(t1.x, t0.y)), c = fetch(level, ivec2(t0.x, t1.y)), d = fetch(level, t1);
    float farthest = min(min(a.x, b.x), min(c.x, d.x));
    float nearestDrawn = max(max(a.y, b.y), max(c.y, d.y));
    if (farthest <= nearest) return 0;
    float slide = Extra.x * (nearestDrawn - nearest);
    float allowed = slide > 1e-6 ? float(Counts.z) / slide : 1.0;
    return int(clamp(allowed, 1.0 / 64.0, 1.0) * 64.0);
}

void main() {
    int id = int(gl_FragCoord.y) * 256 + int(gl_FragCoord.x);
    int answer = 0;
    if (id < Counts.x) {
        vec3 corner = texelFetch(OcclusionBoxes, id * 2).xyz;
        answer = check(corner - GROW, corner + (16.0 + GROW), Counts.w != 0);
    } else if (id < Counts.x + Counts.y) {
        int b = Counts.x * 2 + (id - Counts.x) * 2;
        answer = check(texelFetch(OcclusionBoxes, b).xyz - 0.25, texelFetch(OcclusionBoxes, b + 1).xyz + 0.25, true);
    }
    fragColor = vec4(float(answer) / 255.0);
}

package com.afterburner.labs.shaderpack;

public final class UpscaleShaders {
	public static final String BLOCK = "AbUpscale";
	public static final String SAMPLER = "InSampler";

	private UpscaleShaders() {
	}

	private static final String HEADER = """
		#version 330
		#extension GL_ARB_separate_shader_objects : require
		""";

	public static final String PLAIN = HEADER + """
		layout(std140) uniform AbUpscale {
			vec4 Upscale;
			vec4 Source;
		};
		uniform sampler2D InSampler;
		layout(location = 0) out vec4 ab_Color;

		void main() {
			ab_Color = vec4(texture(InSampler, gl_FragCoord.xy / Upscale.xy).rgb, 1.0);
		}
		""";

	public static final String FAST = HEADER + """
		layout(std140) uniform AbUpscale {
			vec4 Upscale;
			vec4 Source;
		};
		uniform sampler2D InSampler;
		layout(location = 0) out vec4 ab_Color;

		void main() {
			vec2 uv = gl_FragCoord.xy / Upscale.xy;
			vec2 d = 1.0 / Source.xy;
			vec3 c = texture(InSampler, uv).rgb;
			vec3 a = texture(InSampler, uv + vec2(0.0, -d.y)).rgb;
			vec3 b = texture(InSampler, uv + vec2(-d.x, 0.0)).rgb;
			vec3 e = texture(InSampler, uv + vec2(d.x, 0.0)).rgb;
			vec3 f = texture(InSampler, uv + vec2(0.0, d.y)).rgb;
			vec3 lo = min(min(min(a, b), min(e, f)), c);
			vec3 hi = max(max(max(a, b), max(e, f)), c);
			vec3 sharp = c + Upscale.z * (c - 0.25 * (a + b + e + f));
			ab_Color = vec4(clamp(sharp, lo, hi), 1.0);
		}
		""";

	public static final String VERTEX = HEADER + """
		void main() {
			vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
			gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
		}
		""";

	private static final String COMMON = HEADER + """
		layout(std140) uniform AbUpscale {
			vec4 Upscale;
			vec4 Source;
		};
		uniform sampler2D InSampler;
		layout(location = 0) out vec4 ab_Color;

		ivec2 lastTexel();

		vec3 fetch(ivec2 p) {
			return texelFetch(InSampler, clamp(p, ivec2(0), lastTexel()), 0).rgb;
		}

		float luma(vec3 c) {
			return c.b * 0.5 + (c.r * 0.5 + c.g);
		}
		""";

	public static final String EASU = COMMON + """
		void edge(inout vec2 dir, inout float len, float w, float a, float b, float c, float d, float e) {
			float dirX = d - b;
			float rangeX = max(abs(d - c), abs(c - b));
			float lenX = rangeX > 0.0 ? clamp(abs(dirX) / rangeX, 0.0, 1.0) : 0.0;
			dir.x += dirX * w;
			len += lenX * lenX * w;
			float dirY = e - a;
			float rangeY = max(abs(e - c), abs(c - a));
			float lenY = rangeY > 0.0 ? clamp(abs(dirY) / rangeY, 0.0, 1.0) : 0.0;
			dir.y += dirY * w;
			len += lenY * lenY * w;
		}

		void tap(inout vec3 sum, inout float weight, vec2 off, vec2 dir, vec2 len2, float lob, float clp, vec3 c) {
			vec2 v = vec2(off.x * dir.x + off.y * dir.y, off.y * dir.x - off.x * dir.y) * len2;
			float d2 = min(dot(v, v), clp);
			float wB = 0.4 * d2 - 1.0;
			float wA = lob * d2 - 1.0;
			float w = (1.5625 * wB * wB - 0.5625) * (wA * wA);
			sum += c * w;
			weight += w;
		}

		ivec2 lastTexel() {
			return ivec2(Source.xy) - 1;
		}

		void main() {
			vec2 pp = (floor(gl_FragCoord.xy) + 0.5) * (Source.xy / Upscale.xy) - 0.5;
			vec2 fp = floor(pp);
			pp -= fp;
			ivec2 at = ivec2(fp);
			vec3 b = fetch(at + ivec2(0, -1));
			vec3 c = fetch(at + ivec2(1, -1));
			vec3 e = fetch(at + ivec2(-1, 0));
			vec3 f = fetch(at);
			vec3 g = fetch(at + ivec2(1, 0));
			vec3 h = fetch(at + ivec2(2, 0));
			vec3 i = fetch(at + ivec2(-1, 1));
			vec3 j = fetch(at + ivec2(0, 1));
			vec3 k = fetch(at + ivec2(1, 1));
			vec3 l = fetch(at + ivec2(2, 1));
			vec3 n = fetch(at + ivec2(0, 2));
			vec3 o = fetch(at + ivec2(1, 2));
			float bL = luma(b), cL = luma(c), eL = luma(e), fL = luma(f), gL = luma(g), hL = luma(h);
			float iL = luma(i), jL = luma(j), kL = luma(k), lL = luma(l), nL = luma(n), oL = luma(o);

			vec2 dir = vec2(0.0);
			float len = 0.0;
			edge(dir, len, (1.0 - pp.x) * (1.0 - pp.y), bL, eL, fL, gL, jL);
			edge(dir, len, pp.x * (1.0 - pp.y), cL, fL, gL, hL, kL);
			edge(dir, len, (1.0 - pp.x) * pp.y, fL, iL, jL, kL, nL);
			edge(dir, len, pp.x * pp.y, gL, jL, kL, lL, oL);

			float dirR = dot(dir, dir);
			dir = dirR < 1.0 / 32768.0 ? vec2(1.0, 0.0) : dir * inversesqrt(dirR);
			len *= 0.5;
			len *= len;
			float stretch = dot(dir, dir) / max(abs(dir.x), abs(dir.y));
			vec2 len2 = vec2(1.0 + (stretch - 1.0) * len, 1.0 - 0.5 * len);
			float lob = 0.5 - 0.29 * len;
			float clp = 1.0 / lob;

			vec3 sum = vec3(0.0);
			float weight = 0.0;
			tap(sum, weight, vec2(0.0, -1.0) - pp, dir, len2, lob, clp, b);
			tap(sum, weight, vec2(1.0, -1.0) - pp, dir, len2, lob, clp, c);
			tap(sum, weight, vec2(-1.0, 1.0) - pp, dir, len2, lob, clp, i);
			tap(sum, weight, vec2(0.0, 1.0) - pp, dir, len2, lob, clp, j);
			tap(sum, weight, vec2(0.0, 0.0) - pp, dir, len2, lob, clp, f);
			tap(sum, weight, vec2(-1.0, 0.0) - pp, dir, len2, lob, clp, e);
			tap(sum, weight, vec2(1.0, 1.0) - pp, dir, len2, lob, clp, k);
			tap(sum, weight, vec2(2.0, 1.0) - pp, dir, len2, lob, clp, l);
			tap(sum, weight, vec2(2.0, 0.0) - pp, dir, len2, lob, clp, h);
			tap(sum, weight, vec2(1.0, 0.0) - pp, dir, len2, lob, clp, g);
			tap(sum, weight, vec2(1.0, 2.0) - pp, dir, len2, lob, clp, o);
			tap(sum, weight, vec2(0.0, 2.0) - pp, dir, len2, lob, clp, n);
			vec3 lo = min(min(f, g), min(j, k));
			vec3 hi = max(max(f, g), max(j, k));
			ab_Color = vec4(weight > 0.0 ? clamp(sum / weight, lo, hi) : f, 1.0);
		}
		""";

	public static final String RCAS = COMMON + """
		ivec2 lastTexel() {
			return ivec2(Upscale.xy) - 1;
		}

		void main() {
			ivec2 p = ivec2(gl_FragCoord.xy);
			vec3 b = fetch(p + ivec2(0, -1));
			vec3 d = fetch(p + ivec2(-1, 0));
			vec3 e = fetch(p);
			vec3 f = fetch(p + ivec2(1, 0));
			vec3 h = fetch(p + ivec2(0, 1));
			vec3 lo = min(min(min(b, d), min(f, h)), e);
			vec3 hi = max(max(max(b, d), max(f, h)), e);
			vec3 hitMin = lo / max(4.0 * hi, 1e-5);
			vec3 hitMax = (1.0 - hi) / min(4.0 * lo - 4.0, -1e-5);
			vec3 lobes = max(-hitMin, hitMax);
			float lobe = max(-0.1875, min(max(lobes.r, max(lobes.g, lobes.b)), 0.0)) * Upscale.z;
			ab_Color = vec4((lobe * (b + d + f + h) + e) / (4.0 * lobe + 1.0), 1.0);
		}
		""";
}

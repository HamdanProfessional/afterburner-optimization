package com.afterburner.labs.shaderpack;

public final class CenterDepthMath {
	private CenterDepthMath() {
	}

	public static final double DEFAULT_HALFLIFE = 1.0;

	public static final String SAMPLE = """
		#version 330
		#extension GL_ARB_separate_shader_objects : require
		uniform sampler2D InSampler;
		layout(location = 0) out vec4 ab_Color;

		void main() {
			float d = texelFetch(InSampler, textureSize(InSampler, 0) / 2, 0).r;
			uint u = floatBitsToUint(d);
			ab_Color = vec4(float(u & 255u), float((u >> 8u) & 255u), float((u >> 16u) & 255u), float(u >> 24u)) / 255.0;
		}
		""";

	public static int[] encode(float depth) {
		int u = Float.floatToRawIntBits(depth);
		int[] bytes = new int[4];
		for (int k = 0; k < 4; k++) {
			float written = (float) (u >>> (8 * k) & 255) / 255.0F;
			bytes[k] = Math.round(written * 255.0F);
		}
		return bytes;
	}

	public static float decode(int[] bytes) {
		return Float.intBitsToFloat(bytes[0] & 255 | (bytes[1] & 255) << 8 | (bytes[2] & 255) << 16 | (bytes[3] & 255) << 24);
	}

	public static double smooth(double previous, double depth, double seconds, double halflife) {
		if (Double.isNaN(previous)) return depth;
		double h = halflife * 0.1;
		if (h <= 0.0) return depth;
		return previous + (1.0 - Math.pow(2.0, -seconds / h)) * (depth - previous);
	}
}

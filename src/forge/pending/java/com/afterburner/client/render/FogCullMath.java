package com.afterburner.client.render;

public final class FogCullMath {
	private FogCullMath() {
	}

	public static float linear(float distance, float start, float end) {
		if (distance <= start) return 0.0F;
		if (distance >= end) return 1.0F;
		return (distance - start) / (end - start);
	}

	public static float total(float spherical, float cylindrical, float envStart, float envEnd, float rdStart, float rdEnd) {
		return Math.max(linear(spherical, envStart, envEnd), linear(cylindrical, rdStart, rdEnd));
	}

	public static float sphericalDistance(float x, float y, float z) {
		return (float) Math.sqrt((double) x * x + (double) y * y + (double) z * z);
	}

	public static float cylindricalDistance(float x, float y, float z) {
		return Math.max((float) Math.sqrt((double) x * x + (double) z * z), Math.abs(y));
	}

	public static double cutoff(float start, float end) {
		if (Float.isNaN(start) || Float.isNaN(end)) return Double.POSITIVE_INFINITY;
		return end > start ? end : Math.nextUp(start);
	}

	private static double gap(double lo, double hi) {
		return Math.max(Math.max(lo, -hi), 0.0);
	}

	public static double nearestSpherical(double x0, double y0, double z0, double x1, double y1, double z1) {
		double gx = gap(x0, x1), gy = gap(y0, y1), gz = gap(z0, z1);
		return Math.sqrt(gx * gx + gy * gy + gz * gz);
	}

	public static double nearestCylindrical(double x0, double y0, double z0, double x1, double y1, double z1) {
		double gx = gap(x0, x1), gz = gap(z0, z1);
		return Math.max(Math.sqrt(gx * gx + gz * gz), gap(y0, y1));
	}

	public static boolean fullyFogged(double x0, double y0, double z0, double x1, double y1, double z1, double sphericalCutoff, double cylindricalCutoff, double lead) {
		return nearestSpherical(x0, y0, z0, x1, y1, z1) >= sphericalCutoff + lead
				|| nearestCylindrical(x0, y0, z0, x1, y1, z1) >= cylindricalCutoff + lead;
	}
}

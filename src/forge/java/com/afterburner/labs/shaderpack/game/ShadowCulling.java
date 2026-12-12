package com.afterburner.labs.shaderpack.game;

import java.util.Locale;

final class ShadowCulling {
	static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.shadowCulling"));

	enum Mode {
		DISTANCE, ADVANCED, SAFE_ZONE
	}

	static final double ANGLE_SLACK = 0.2;
	static final double TURN = 0.08;
	static final double MOVE = 4.0, OVERHANG = 2.0;
	private static final double ALWAYS = 16.0;
	static final double SECTION_RADIUS = 8.0 * Math.sqrt(3.0);

	private final Mode mode;
	private final double voxelDistance;
	private final double[] planes = new double[16];
	private double lx, ly, lz, depth;
	private final double[] pickedView = new double[9];
	private double pickedProjection0, pickedProjection1;
	private boolean ready;

	ShadowCulling(String setting, double voxelDistance) {
		this.mode = ENABLED ? mode(setting) : Mode.DISTANCE;
		this.voxelDistance = voxelDistance;
	}

	static Mode mode(String value) {
		return switch (value.strip().toLowerCase(Locale.ROOT)) {
			case "true" -> Mode.ADVANCED;
			case "reversed", "safe_zone" -> Mode.SAFE_ZONE;
			default -> Mode.DISTANCE;
		};
	}

	Mode mode() {
		return this.mode;
	}

	boolean active() {
		return this.mode != Mode.DISTANCE;
	}

	void begin(double[] projection, double[] view, double lightX, double lightY, double lightZ, double depth) {
		double[] clip = multiply(projection, view);
		sides(clip, this.planes);
		double length = Math.sqrt(lightX * lightX + lightY * lightY + lightZ * lightZ);
		this.lx = lightX / length;
		this.ly = lightY / length;
		this.lz = lightZ / length;
		this.depth = depth;
		rotation(view, this.pickedView);
		this.pickedProjection0 = projection[0];
		this.pickedProjection1 = projection[5];
		this.ready = true;
	}

	boolean stale(double[] projection, double[] view) {
		if (!this.ready) return true;
		if (Math.abs(projection[0] - this.pickedProjection0) > 1e-3 * Math.abs(this.pickedProjection0)
				|| Math.abs(projection[5] - this.pickedProjection1) > 1e-3 * Math.abs(this.pickedProjection1)) {
			return true;
		}
		double[] now = new double[9];
		rotation(view, now);
		for (int i = 0; i < 9; i++) if (Math.abs(now[i] - this.pickedView[i]) >= TURN) return true;
		return false;
	}

	boolean keep(double x, double y, double z) {
		if (this.mode == Mode.DISTANCE || !this.ready) return true;
		return keep(this.planes, this.lx, this.ly, this.lz, this.depth, this.mode == Mode.SAFE_ZONE ? this.voxelDistance : 0.0, x, y, z);
	}

	static boolean keep(double[] planes, double lx, double ly, double lz, double depth, double safeZone, double x, double y, double z) {
		double distance = Math.sqrt(x * x + y * y + z * z);
		if (distance < ALWAYS) return true;
		if (safeZone > 0.0) {
			double reach = safeZone + SECTION_RADIUS + MOVE;
			if (Math.abs(x) <= reach && Math.abs(y) <= reach && Math.abs(z) <= reach) return true;
		}
		double radius = SECTION_RADIUS + OVERHANG + MOVE + ANGLE_SLACK * distance;
		for (int i = 0; i < 4; i++) {
			double nx = planes[i * 4], ny = planes[i * 4 + 1], nz = planes[i * 4 + 2], d = planes[i * 4 + 3];
			double value = nx * x + ny * y + nz * z + d;
			double along = nx * lx + ny * ly + nz * lz;
			if (along < 0.0) value -= depth * along;
			if (value < -radius) return false;
		}
		return true;
	}

	static void sides(double[] clip, double[] out) {
		for (int i = 0; i < 4; i++) {
			int row = i >> 1;
			double sign = (i & 1) == 0 ? 1.0 : -1.0;
			double a = clip[3] + sign * clip[row], b = clip[7] + sign * clip[4 + row], c = clip[11] + sign * clip[8 + row];
			double d = clip[15] + sign * clip[12 + row];
			double length = Math.sqrt(a * a + b * b + c * c);
			out[i * 4] = a / length;
			out[i * 4 + 1] = b / length;
			out[i * 4 + 2] = c / length;
			out[i * 4 + 3] = d / length;
		}
	}

	static double[] multiply(double[] a, double[] b) {
		double[] out = new double[16];
		for (int col = 0; col < 4; col++) {
			for (int row = 0; row < 4; row++) {
				double sum = 0.0;
				for (int k = 0; k < 4; k++) sum += a[k * 4 + row] * b[col * 4 + k];
				out[col * 4 + row] = sum;
			}
		}
		return out;
	}

	private static void rotation(double[] m, double[] out) {
		for (int col = 0; col < 3; col++) for (int row = 0; row < 3; row++) out[col * 3 + row] = m[col * 4 + row];
	}
}

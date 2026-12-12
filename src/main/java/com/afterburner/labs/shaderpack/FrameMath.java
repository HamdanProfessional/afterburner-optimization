package com.afterburner.labs.shaderpack;

import java.time.LocalDateTime;

public final class FrameMath {
	private FrameMath() {
	}

	public static final int GL_LINEAR = 9729;
	public static final int GL_EXP2 = 2049;

	public record Fog(int mode, int shape, float start, float end, float density, float red, float green, float blue) {}

	public static Fog fog(float environmentalStart, float environmentalEnd, float density, float red, float green, float blue) {
		return new Fog(density < 0.0F ? GL_LINEAR : GL_EXP2, 1, environmentalStart, environmentalEnd, Math.max(0.0F, density), red, green, blue);
	}

	public static float[] renderDistanceFog(int chunks) {
		float blocks = chunks * 16;
		float span = Math.max(4.0F, Math.min(64.0F, blocks / 10.0F));
		return new float[] {blocks - span, blocks};
	}

	public static float linearFog(float distance, float start, float end) {
		if (distance <= start) return 0.0F;
		if (distance >= end) return 1.0F;
		return (distance - start) / (end - start);
	}

	public static float totalFog(float spherical, float cylindrical, float environmentalStart, float environmentalEnd,
			float renderDistanceStart, float renderDistanceEnd) {
		return Math.max(linearFog(spherical, environmentalStart, environmentalEnd), linearFog(cylindrical, renderDistanceStart, renderDistanceEnd));
	}

	public static float cylindricalDistance(float x, float y, float z) {
		return Math.max((float) Math.sqrt(x * x + z * z), Math.abs(y));
	}

	public static final float SHADOW_NEAR = 0.05F, SHADOW_FAR = 256.0F;

	public static float[] shadowProjection(float halfWidth, float near, float far, float fovDegrees) {
		if (!(near > 0.0F)) near = SHADOW_NEAR;
		if (!(far > near)) far = Math.max(SHADOW_FAR, near + 1.0F);
		float[] m = new float[16];
		if (fovDegrees > 0.0F && fovDegrees < 180.0F) {
			float f = (float) (1.0 / Math.tan(Math.toRadians(fovDegrees) / 2.0));
			m[0] = f;
			m[5] = f;
			m[10] = (far + near) / (near - far);
			m[11] = -1.0F;
			m[14] = 2.0F * far * near / (near - far);
		} else {
			m[0] = 1.0F / halfWidth;
			m[5] = 1.0F / halfWidth;
			m[10] = 2.0F / (near - far);
			m[14] = (far + near) / (near - far);
			m[15] = 1.0F;
		}
		return m;
	}

	public static float shadowRenderDistance(float shadowDistance, float renderMul, float unlimited) {
		return renderMul >= 0.0F ? shadowDistance * renderMul : unlimited;
	}

	public static int heldLight(int mainEmission, int offEmission, boolean oldHandLight) {
		return oldHandLight ? Math.max(mainEmission, offEmission) : mainEmission;
	}

	public static int[] currentDate(LocalDateTime t) {
		return new int[] {t.getYear(), t.getMonthValue(), t.getDayOfMonth()};
	}

	public static int[] currentTime(LocalDateTime t) {
		return new int[] {t.getHour(), t.getMinute(), t.getSecond()};
	}

	public static int[] currentYearTime(LocalDateTime t) {
		int since = (t.getDayOfYear() - 1) * 86400 + t.getHour() * 3600 + t.getMinute() * 60 + t.getSecond();
		return new int[] {since, t.toLocalDate().lengthOfYear() * 86400 - since};
	}
}

package com.afterburner.client.render;

public final class SlowAnimations {
	public static final int STRIDE = Math.max(2, Math.min(8, Integer.getInteger("afterburner.slowAnimationStride", 2)));
	public static final int MIN_PIXELS = Integer.getInteger("afterburner.slowAnimationPixels", 128 * 128);
	private static int phases;

	private SlowAnimations() {
	}

	public static int nextPhase() {
		return phases++;
	}

	public static boolean big(int width, int height) {
		return (long) width * height >= MIN_PIXELS;
	}

	public static boolean waits(int ticks, int phase, int stride) {
		return (ticks + phase) % stride != 0;
	}
}

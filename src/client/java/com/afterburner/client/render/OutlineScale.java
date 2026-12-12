package com.afterburner.client.render;

public final class OutlineScale {
	public static boolean blitting;

	private OutlineScale() {
	}

	public static int half(int size) {
		return Math.max(1, (size + 1) >> 1);
	}
}

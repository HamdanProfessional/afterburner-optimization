package com.afterburner.labs.lod;

import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Locale;

final class LodPacing {
	private static final boolean ALLOWED = Boolean.parseBoolean(System.getProperty("afterburner.lodPacing", "true"));
	private static final long MAX_REST_MILLIS = 50;
	private static volatile boolean shared;

	private LodPacing() {
	}

	static void detect() {
		if (!ALLOWED || !RenderSystem.isOnRenderThread()) return;
		String r = GlUtil.getRenderer().toLowerCase(Locale.ROOT);
		boolean amdApu = r.contains("radeon") && r.contains("graphics") && !r.contains(" rx ") && !r.contains(" pro ");
		shared = r.contains("intel") && !r.contains("arc") || amdApu;
	}

	private static final ThreadLocal<long[]> OWED = ThreadLocal.withInitial(() -> new long[1]);

	static void rest(long workedNanos) {
		if (!shared || workedNanos <= 0) return;
		long[] owed = OWED.get();
		owed[0] = Math.min(owed[0] + workedNanos, MAX_REST_MILLIS * 1_000_000L);
		if (owed[0] < 2_000_000L) return;
		long start = System.nanoTime();
		try {
			Thread.sleep(owed[0] / 1_000_000L);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		owed[0] = Math.max(0, owed[0] - (System.nanoTime() - start));
	}
}

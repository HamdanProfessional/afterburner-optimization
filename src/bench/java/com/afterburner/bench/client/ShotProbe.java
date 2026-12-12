package com.afterburner.bench.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

public final class ShotProbe {
	private static final int[] AT;
	private static long opened;
	private static int next;
	private static long turnedAt;

	static {
		String list = System.getProperty("afterburner.shotAt", "");
		AT = list.isBlank() ? new int[0] : java.util.Arrays.stream(list.split(",")).mapToInt(s -> Integer.parseInt(s.strip())).toArray();
	}

	private ShotProbe() {
	}

	public static void onFrame(Minecraft mc) {
		if (next >= AT.length || mc.level == null || mc.player == null) return;
		long now = System.nanoTime();
		if (opened == 0) opened = now;
		double seconds = (now - opened) / 1e9;
		if (turnedAt == 0 && seconds >= AT[next]) {
			mc.player.setYRot(next * 90f);
			mc.player.setXRot(0f);
			turnedAt = now;
		} else if (turnedAt != 0 && now - turnedAt > 1_000_000_000L) {
			Screenshot.grab(mc.gameDirectory, "shot-" + AT[next] + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {
			});
			next++;
			turnedAt = 0;
		}
	}
}

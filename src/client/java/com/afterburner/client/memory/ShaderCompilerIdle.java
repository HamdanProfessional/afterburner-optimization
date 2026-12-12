package com.afterburner.client.memory;

import com.afterburner.Afterburner;
import java.lang.ref.WeakReference;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ShaderCompilerIdle {
	public interface Pool {
		int afterburner$releaseIdle(long idleNanos);
	}

	private static final long IDLE_NANOS = Math.max(1, Long.getLong("afterburner.shaderCompilerIdleSeconds", 60)) * 1_000_000_000L;
	private static final long CHECK_NANOS = 5_000_000_000L;
	private static final CopyOnWriteArrayList<WeakReference<Pool>> POOLS = new CopyOnWriteArrayList<>();
	private static long nextCheck;
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkShaderCompilerIdle");
	private static int checkState;

	private ShaderCompilerIdle() {
	}

	public static void track(Pool pool) {
		POOLS.removeIf(ref -> ref.get() == null);
		POOLS.add(new WeakReference<>(pool));
	}

	public static void onFrame() {
		if (POOLS.isEmpty()) return;
		if (CHECK && checkState == 1) {
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (mc.level != null && mc.player != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)) {
				checkState = 2;
				note("Shader compiler check: reloading resources with no compiler left");
				mc.reloadResourcePacks().thenRun(() -> {
					note("Shader compiler check: resources reloaded; the game closes once the new compilers are let go too");
					checkState = 3;
				});
			}
		}
		long now = System.nanoTime();
		if (now - nextCheck < 0) return;
		nextCheck = now + CHECK_NANOS;
		for (WeakReference<Pool> ref : POOLS) {
			Pool pool = ref.get();
			if (pool == null) continue;
			int released = pool.afterburner$releaseIdle(IDLE_NANOS);
			if (released == 0) continue;
			note("Shader compiler idle for " + IDLE_NANOS / 1_000_000_000L + " s: let go of " + released + " compiler(s) and their tables");
			if (CHECK && checkState == 0) checkState = 1;
			else if (CHECK && checkState == 3) {
				checkState = 4;
				net.minecraft.client.Minecraft.getInstance().stop();
			}
		}
	}

	private static void note(String message) {
		Afterburner.LOGGER.info(message);
		if (CHECK) System.err.println("[afterburner check] " + message);
	}
}

package com.afterburner.client.system;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.Util;
import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.ForkJoinPool;

public final class FramesFirst {
	private static final boolean ON = Features.WORKER_PRIORITY.enabled() && Runtime.getRuntime().availableProcessors() <= 4;
	private static final boolean RENDER = Boolean.parseBoolean(System.getProperty("afterburner.renderPriority", "true"));
	private static final boolean JVM = Boolean.parseBoolean(System.getProperty("afterburner.jvmThreads", "true"));
	private static final int LOAD_FPS = Boolean.parseBoolean(System.getProperty("afterburner.loadCap", "true")) ? 60 : 0;
	private static final boolean WORKERS = Boolean.parseBoolean(System.getProperty("afterburner.loadWorkers", "true"));
	private static final float START = Float.parseFloat(System.getProperty("afterburner.playAt", "1.0")), PLAY_ANYWAY = 0.9f, END = 0.6f;
	private static final long CHECK_NANOS = 250_000_000L, PLAY_ANYWAY_NANOS = 60_000_000_000L, LOAD_CAP_NANOS = 120_000_000_000L;
	private static final long SETTLE_NANOS = 1_000_000_000L, SETTLE_MAX_NANOS = 10_000_000_000L;
	private static final boolean SETTLE = Boolean.parseBoolean(System.getProperty("afterburner.playSettle", "true"));
	private static boolean started, playing, logged, wasLoading, readySeen;
	private static volatile boolean inWorldLoading;
	private static long nextCheck, loadingSince, readySince, countSince;
	private static int lastCount = -1;

	private FramesFirst() {
	}

	public static void onFrame(Minecraft mc) {
		if (!ON) return;
		long now = System.nanoTime();
		if (!started) {
			started = true;
			if (WORKERS) workers(true);
		} else if (now - nextCheck < 0) {
			return;
		}
		nextCheck = now + CHECK_NANOS;
		float loaded = loaded(mc);
		boolean loadingNow = !playing && loaded > 0;
		if (loadingNow && !wasLoading) {
			loadingSince = now;
			readySeen = false;
		}
		wasLoading = loadingNow;
		int count = mc.level != null ? mc.level.getChunkSource().getLoadedChunksCount() : -1;
		if (count != lastCount) {
			lastCount = count;
			countSince = now;
		}
		boolean play;
		if (playing) {
			play = loaded >= END;
		} else {
			boolean ready = loaded >= START && mc.levelRenderer.hasRenderedAllSections();
			if (ready && !readySeen) {
				readySeen = true;
				readySince = now;
			}
			boolean settled = !SETTLE || now - countSince >= SETTLE_NANOS || now - readySince >= SETTLE_MAX_NANOS;
			play = ready && settled || loaded >= PLAY_ANYWAY && loadingNow && now - loadingSince >= PLAY_ANYWAY_NANOS;
		}
		inWorldLoading = loadingNow && !play && now - loadingSince < LOAD_CAP_NANOS;
		if (play == playing) return;
		playing = play;
		if (RENDER) Thread.currentThread().setPriority(play ? Thread.NORM_PRIORITY + 2 : Thread.NORM_PRIORITY);
		if (JVM) JvmThreads.setPlaying(play);
		if (WORKERS) workers(!play);
		if (!logged) {
			logged = true;
			Afterburner.LOGGER.info("[Afterburner] Frames first while playing ({} cores): render thread {}, JVM threads {}; while loading: {} FPS cap, {}",
					Runtime.getRuntime().availableProcessors(), RENDER ? "above normal" : "as is", JVM ? "at normal" : "as is",
					LOAD_FPS > 0 ? LOAD_FPS : "no", WORKERS ? "one more worker" : "vanilla's workers");
		}
	}

	private static void workers(boolean loading) {
		if (!(Util.backgroundExecutor() instanceof ForkJoinPool pool)) return;
		int base = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
		int want = loading ? base + 1 : base;
		int now = pool.getParallelism();
		if (now != want && (now == base || now == base + 1)) pool.setParallelism(want);
	}

	public static int loadCap() {
		return LOAD_FPS > 0 && inWorldLoading ? LOAD_FPS : 0;
	}

	private static float loaded(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.screen instanceof LevelLoadingScreen || mc.screen instanceof ReceivingLevelScreen) return 0;
		int r = Math.max(1, mc.options.getEffectiveRenderDistance() - 1);
		ChunkPos center = mc.player.chunkPosition();
		ClientChunkCache chunks = mc.level.getChunkSource();
		int want = 0, have = 0;
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > r * r) continue;
				want++;
				if (chunks.hasChunk(center.x + dx, center.z + dz)) have++;
			}
		}
		return have / (float) want;
	}
}

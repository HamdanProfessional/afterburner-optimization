package com.afterburner.ai;

import com.afterburner.Afterburner;

import java.util.concurrent.atomic.AtomicLong;

public final class AiCheck {
	public static final boolean ENABLED = Boolean.getBoolean("afterburner.checkMobAi");
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	private static final AtomicLong MASKED = new AtomicLong();

	public static final boolean TIMING = Boolean.getBoolean("afterburner.timeMobAi");
	private static final AtomicLong NANOS = new AtomicLong(), BRAINS = new AtomicLong();

	public static void time(long nanos) {
		NANOS.addAndGet(nanos);
		BRAINS.incrementAndGet();
	}

	static {
		if (ENABLED || TIMING) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				try {
					java.nio.file.Files.writeString(java.nio.file.Path.of("afterburner-aicheck.txt"), summary() + " | start step: " + NANOS.get() / 1_000_000 + " ms over " + BRAINS.get() + " brain ticks\n");
				} catch (java.io.IOException ignored) {
				}
			}));
		}
	}

	private AiCheck() {
	}

	public static void result(String what, boolean same, Object details) {
		CHECKED.incrementAndGet();
		if (!same && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Mob AI check failed ({}): {}", what, details);
		}
	}

	public static void masked(boolean stayedStopped, Object behavior) {
		MASKED.incrementAndGet();
		result("memoryMask", stayedStopped, "skipped behavior started anyway: " + behavior);
	}

	public static String summary() {
		return "mob AI check: " + String.format("%,d", CHECKED.get()) + " compared (" + String.format("%,d", MASKED.get())
				+ " memory-mask skips), " + WRONG.get() + " different";
	}
}

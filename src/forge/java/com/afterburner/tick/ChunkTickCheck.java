package com.afterburner.tick;

import com.afterburner.Afterburner;

import java.util.concurrent.atomic.AtomicLong;

public final class ChunkTickCheck {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkChunkTicks") || Boolean.getBoolean("afterburner.checkChunkTickStore");
	private static final AtomicLong COMPARED = new AtomicLong(), DIFFERENT = new AtomicLong();
	private static final AtomicLong DRAINS = new AtomicLong(), SAVES = new AtomicLong(), PRECIP = new AtomicLong(), PRECIP_WRONG = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			Afterburner.LOGGER.info(summary());
			System.out.println("[afterburner] " + summary());
		}, "afterburner-tickcheck"));
	}

	private ChunkTickCheck() {
	}

	public static void compared(boolean same, String what, Object vanilla, Object ours) {
		long n = COMPARED.incrementAndGet();
		if (!same && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Scheduled tick store differs from vanilla in {}: vanilla {} / ours {}", what, vanilla, ours);
		}
		if (n % 1_000_000 == 0) Afterburner.LOGGER.info(summary());
	}

	public static void drained() {
		DRAINS.incrementAndGet();
	}

	public static void saved() {
		SAVES.incrementAndGet();
	}

	public static void precipitation(boolean skippedButVanillaWouldFreeze) {
		PRECIP.incrementAndGet();
		if (skippedButVanillaWouldFreeze && PRECIP_WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Precipitation skip: vanilla would have frozen a block that was skipped");
		}
	}

	public static long different() {
		return DIFFERENT.get() + PRECIP_WRONG.get();
	}

	public static String summary() {
		return "scheduled tick check: " + String.format("%,d", COMPARED.get()) + " compared (" + String.format("%,d", DRAINS.get()) + " polls, "
				+ String.format("%,d", SAVES.get()) + " saved lists), " + DIFFERENT.get() + " different; precipitation skips "
				+ String.format("%,d", PRECIP.get()) + " checked, " + PRECIP_WRONG.get() + " wrong";
	}
}

package com.afterburner.worldgen;

import com.afterburner.Afterburner;

import java.util.concurrent.atomic.AtomicLong;

public final class OreVeinShare {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkOres");
	public static final boolean BAND = !"false".equals(System.getProperty("afterburner.oreBand"));
	private static final AtomicLong SHARED = new AtomicLong(), CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-ore-check"));
	}

	private OreVeinShare() {
	}

	public static void shared() {
		SHARED.incrementAndGet();
	}

	public static float compare(float shared, float vanilla) {
		CHECKED.incrementAndGet();
		if (Float.floatToIntBits(shared) != Float.floatToIntBits(vanilla) && DIFFERENT.incrementAndGet() <= 5) {
			Afterburner.LOGGER.warn("Ore vein check: our noise gave {}, vanilla {}", shared, vanilla);
		}
		return shared;
	}

	public static String summary() {
		return "ore vein check: " + String.format("%,d", SHARED.get()) + " noises shared, " + String.format("%,d", CHECKED.get())
				+ " blocks compared, " + DIFFERENT.get() + " different";
	}
}

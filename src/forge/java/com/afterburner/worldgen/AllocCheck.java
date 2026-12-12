package com.afterburner.worldgen;

import com.afterburner.Afterburner;

import java.util.concurrent.atomic.AtomicLong;

public final class AllocCheck {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkAllocCuts");
	public static final int ORE = 0, BEARD = 1, VEINS = 2, ENV = 3, SECTION = 4, GEODE = 5;
	private static final String[] NAMES = {"ore answers", "beard samples", "ore veins", "biome attribute lists", "saved section tags", "geode list walks"};
	private static final AtomicLong[] CHECKED = {new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong()};
	private static final AtomicLong[] DIFFERENT = {new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong(), new AtomicLong()};

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-alloc-check"));
	}

	private AllocCheck() {
	}

	public static void note(int kind, boolean same, String what) {
		long n = CHECKED[kind].incrementAndGet();
		if (!same && DIFFERENT[kind].incrementAndGet() <= 5) Afterburner.LOGGER.warn("Alloc check: different answer for {} ({})", NAMES[kind], what);
		if ((n & 0xFFFFFF) == 0) Afterburner.LOGGER.info("[Afterburner] {}", summary());
	}

	public static void count(int kind) {
		CHECKED[kind].incrementAndGet();
	}

	public static String summary() {
		StringBuilder sb = new StringBuilder("Alloc check:");
		for (int i = 0; i < NAMES.length; i++) {
			sb.append(' ').append(CHECKED[i].get()).append(' ').append(NAMES[i]).append(" compared, ").append(DIFFERENT[i].get()).append(" different (must be 0);");
		}
		return sb.toString();
	}
}

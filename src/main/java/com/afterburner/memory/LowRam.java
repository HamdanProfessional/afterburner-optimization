package com.afterburner.memory;

import java.lang.management.ManagementFactory;

public final class LowRam {
	public static final long LIMIT = 6L << 30;
	public static final long RAM = ram();
	public static final boolean ACTIVE = decide();

	private LowRam() {
	}

	private static long ram() {
		try {
			return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
		} catch (Throwable t) {
			return 0;
		}
	}

	private static boolean decide() {
		String force = System.getProperty("afterburner.lowRam", System.getProperty("afterburner.tightHeap"));
		return force != null ? Boolean.parseBoolean(force) : RAM > 0 && RAM < LIMIT;
	}
}

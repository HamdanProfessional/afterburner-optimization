package com.afterburner;

import java.lang.management.ManagementFactory;

public final class LowRam {
	public static final boolean ACTIVE = totalBytes() < 6L << 30;

	private LowRam() {
	}

	private static long totalBytes() {
		try {
			java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
			if (os instanceof com.sun.management.OperatingSystemMXBean) {
				return ((com.sun.management.OperatingSystemMXBean) os).getTotalPhysicalMemorySize();
			}
		} catch (Throwable ignored) {
		}
		return Long.MAX_VALUE;
	}
}

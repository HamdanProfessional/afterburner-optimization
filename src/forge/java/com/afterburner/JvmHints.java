package com.afterburner;

import java.lang.management.ManagementFactory;

public final class JvmHints {
	private JvmHints() {
	}

	public static void log() {
		try {
			if (Runtime.version().feature() < 25) return;
			if (compactHeaders()) {
				Afterburner.LOGGER.info("Java {}: compact object headers are on", Runtime.version().feature());
			} else {
				Afterburner.LOGGER.info("Java {} is running without compact object headers. Adding -XX:+UseCompactObjectHeaders to the JVM arguments "
						+ "makes every object 4 bytes smaller (less memory in use, and less to collect); remove it again if you see any problem.", Runtime.version().feature());
			}
		} catch (Throwable ignored) {
		}
	}

	private static boolean compactHeaders() {
		com.sun.management.HotSpotDiagnosticMXBean bean = ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
		return Boolean.parseBoolean(bean.getVMOption("UseCompactObjectHeaders").getValue());
	}
}

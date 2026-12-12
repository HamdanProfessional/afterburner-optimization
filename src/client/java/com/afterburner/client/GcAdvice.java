package com.afterburner.client;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;

public final class GcAdvice {
	public static final String FLAG = "-XX:+UseZGC";

	private GcAdvice() {
	}

	public static boolean usingZgc() {
		for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
			if (bean.getName().contains("ZGC")) return true;
		}
		return false;
	}
}

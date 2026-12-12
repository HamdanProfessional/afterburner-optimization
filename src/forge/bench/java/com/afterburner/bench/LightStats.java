package com.afterburner.bench;

import java.util.concurrent.atomic.AtomicLong;

public final class LightStats {
	private static final AtomicLong NANOS = new AtomicLong();
	private static final AtomicLong BATCHES = new AtomicLong();
	private static final AtomicLong STEPS = new AtomicLong();

	private LightStats() {
	}

	public static void add(long nanos) {
		NANOS.addAndGet(nanos);
		BATCHES.incrementAndGet();
	}

	public static void addSteps(int steps) {
		STEPS.addAndGet(steps);
	}

	public static long nanos() {
		return NANOS.get();
	}

	public static long batches() {
		return BATCHES.get();
	}

	public static long steps() {
		return STEPS.get();
	}
}

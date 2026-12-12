package com.afterburner.client.perf;

public final class FrameBudget {
	private final long baseNanos;
	private final int minItems;
	private final int escalateEvery;
	private long start;
	private long limit;
	private int taken;
	private int backlogFrames;
	private int multiplier = 1;

	public FrameBudget(long baseNanos, int minItems, int escalateEvery) {
		this.baseNanos = baseNanos;
		this.minItems = minItems;
		this.escalateEvery = escalateEvery;
	}

	public void begin(long nowNanos) {
		start = nowNanos;
		limit = baseNanos * multiplier;
		taken = 0;
	}

	public boolean allow(long nowNanos) {
		if (taken >= minItems && nowNanos - start >= limit) return false;
		taken++;
		return true;
	}

	public int taken() {
		return taken;
	}

	public void end(boolean backlog) {
		if (!backlog) {
			backlogFrames = 0;
			multiplier = 1;
			return;
		}
		backlogFrames++;
		if (backlogFrames % escalateEvery == 0 && multiplier < 8) multiplier *= 2;
	}

	public int multiplier() {
		return multiplier;
	}
}

package com.afterburner.client.perf;

public final class TickCap {
	private final int cap;
	private long tick = Long.MIN_VALUE;
	private int count;

	public TickCap(int cap) {
		this.cap = cap;
	}

	public boolean allow(long currentTick) {
		if (currentTick != tick) {
			tick = currentTick;
			count = 0;
		}
		return count++ < cap;
	}
}

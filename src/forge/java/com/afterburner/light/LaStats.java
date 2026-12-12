package com.afterburner.light;

import java.util.concurrent.atomic.AtomicLong;

public final class LaStats {
	public static final AtomicLong FANOUT_ROUNDS = new AtomicLong();
	public static final AtomicLong FANOUT_SECTIONS = new AtomicLong();
	public static final AtomicLong FANOUT_CHUNKS = new AtomicLong();
	public static final AtomicLong QUEUE_BATCHES = new AtomicLong();
	public static final AtomicLong QUEUE_TASKS = new AtomicLong();

	public static final boolean CHECK_SKY_FILL = Boolean.getBoolean("afterburner.checkSkyFill");
	public static final AtomicLong SKY_FILLED = new AtomicLong();
	public static final AtomicLong SKY_CHECKED = new AtomicLong();
	public static final AtomicLong SKY_WRONG = new AtomicLong();

	private LaStats() {
	}

	public static String summary() {
		return "Light queue: " + QUEUE_BATCHES.get() + " batches, " + QUEUE_TASKS.get() + " tasks; "
				+ "sky fill: " + SKY_FILLED.get() + " sections filled, " + SKY_CHECKED.get() + " checked, " + SKY_WRONG.get() + " differ; light fan-out: "
				+ FANOUT_ROUNDS.get() + " batched rounds, " + FANOUT_SECTIONS.get() + " sections, " + FANOUT_CHUNKS.get() + " chunk lookups";
	}
}

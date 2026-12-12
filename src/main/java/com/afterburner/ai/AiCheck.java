package com.afterburner.ai;

import com.afterburner.Afterburner;

import java.util.concurrent.atomic.AtomicLong;

public final class AiCheck {
	public static final boolean ENABLED = Boolean.getBoolean("afterburner.checkMobAi");
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	private AiCheck() {
	}

	public static void result(String what, boolean same, Object details) {
		CHECKED.incrementAndGet();
		if (!same && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Mob AI check failed ({}): {}", what, details);
		}
	}

	public static String summary() {
		return "mob AI check: " + String.format("%,d", CHECKED.get()) + " compared, " + WRONG.get() + " different";
	}
}

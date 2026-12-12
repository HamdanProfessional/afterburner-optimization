package com.afterburner.tick;

import com.afterburner.Afterburner;
import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.atomic.AtomicLong;

public final class TickParking {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkTicks");
	public static long parked, woken;
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	private TickParking() {
	}

	public static void checked(long chunk, boolean couldRun) {
		CHECKED.incrementAndGet();
		if (couldRun && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Scheduled tick check failed: chunk {} was set aside but can run its ticks", ChunkPos.unpack(chunk));
		}
	}

	public static void reset() {
		parked = woken = 0;
	}

	public static String summary() {
		String s = "Scheduled ticks: " + String.format("%,d", parked) + " chunks set aside, " + String.format("%,d", woken) + " put back";
		if (CHECK) s += "; check: " + String.format("%,d", CHECKED.get()) + " looked at, " + WRONG.get() + " could have run";
		return s;
	}
}

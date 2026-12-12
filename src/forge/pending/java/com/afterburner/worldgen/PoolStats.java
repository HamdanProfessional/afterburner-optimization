package com.afterburner.worldgen;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class PoolStats {
	public static final boolean ON = Boolean.getBoolean("afterburner.poolStats");
	private static final Map<Integer, long[]> BY_SIZE = new ConcurrentHashMap<>();
	private static final AtomicLong POOLS = new AtomicLong(), EVICTED = new AtomicLong(), EMPTY_AT_ASK = new AtomicLong();

	static {
		if (ON) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-pool-stats"));
	}

	private PoolStats() {
	}

	public static void acquired(int size, boolean hit, int poolSizeBefore) {
		long[] counts = BY_SIZE.computeIfAbsent(size, k -> new long[2]);
		synchronized (counts) {
			counts[hit ? 0 : 1]++;
		}
		if (poolSizeBefore == 0) EMPTY_AT_ASK.incrementAndGet();
	}

	public static void created() {
		POOLS.incrementAndGet();
	}

	public static void evicted(int count) {
		EVICTED.addAndGet(count);
	}

	public static String summary() {
		long hits = 0, misses = 0;
		StringBuilder sizes = new StringBuilder();
		for (Map.Entry<Integer, long[]> e : new TreeMap<>(BY_SIZE).entrySet()) {
			long[] c = e.getValue();
			hits += c[0];
			misses += c[1];
			sizes.append("\n  size ").append(e.getKey()).append(": ").append(c[0]).append(" hits, ").append(c[1]).append(" misses");
		}
		return "density buffer pools: " + hits + " hits, " + misses + " misses, " + POOLS.get() + " pools made, " + EVICTED.get()
				+ " buffers let go by the per-tick cleanup, " + EMPTY_AT_ASK.get() + " asks of an empty pool" + sizes;
	}
}

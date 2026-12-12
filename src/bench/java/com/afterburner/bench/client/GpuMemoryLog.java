package com.afterburner.bench.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class GpuMemoryLog {
	public static final boolean ENABLED = Boolean.getBoolean("afterburner.gpuMemLog");
	private static final Map<Object, Object[]> LIVE = new IdentityHashMap<>();

	private GpuMemoryLog() {
	}

	public static synchronized void add(Object resource, String kind, String label, long bytes) {
		LIVE.put(resource, new Object[]{kind + " " + (label == null ? "?" : label.replaceAll("[0-9]+", "#")), bytes});
	}

	public static synchronized void remove(Object resource) {
		LIVE.remove(resource);
	}

	public static long textureBytes(int width, int height, int layers, int mips, int blockSize, boolean cube) {
		long total = 0;
		for (int i = 0; i < mips; i++) total += (long) Math.max(1, width >> i) * Math.max(1, height >> i) * blockSize;
		return total * (cube ? 6 : layers);
	}

	public static synchronized void dump(Path file) {
		Map<String, long[]> byLabel = new HashMap<>();
		long total = 0;
		for (Object[] e : LIVE.values()) {
			long[] t = byLabel.computeIfAbsent((String) e[0], k -> new long[2]);
			t[0]++;
			t[1] += (long) e[1];
			total += (long) e[1];
		}
		List<Map.Entry<String, long[]>> rows = new ArrayList<>(byLabel.entrySet());
		rows.sort((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]));
		StringBuilder sb = new StringBuilder("total " + (total >> 10) + " KB in " + LIVE.size() + " resources\n");
		for (Map.Entry<String, long[]> r : rows) sb.append(String.format("%10d KB %6d  %s%n", r.getValue()[1] >> 10, r.getValue()[0], r.getKey()));
		try {
			Files.writeString(file, sb);
		} catch (IOException ignored) {
		}
	}
}

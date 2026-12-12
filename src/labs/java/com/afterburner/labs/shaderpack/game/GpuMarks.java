package com.afterburner.labs.shaderpack.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class GpuMarks {
	static final boolean ON = Boolean.getBoolean("afterburner.packGpuTimes");
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final int REPORT_FRAMES = 300;

	private record Frame(List<String> labels, int[] queries) {}

	private static final ArrayDeque<Integer> FREE = new ArrayDeque<>();
	private static final ArrayDeque<Frame> WAITING = new ArrayDeque<>();
	private static final Map<String, double[]> TOTALS = new LinkedHashMap<>();
	private static List<String> labels = new ArrayList<>();
	private static List<Integer> queries = new ArrayList<>();
	private static int frames;
	private static double frameTotal;

	private GpuMarks() {
	}

	static void mark(String label) {
		if (!ON) return;
		Integer q = FREE.poll();
		int id = q != null ? q : GL15C.glGenQueries();
		GL33C.glQueryCounter(id, GL33C.GL_TIMESTAMP);
		labels.add(label);
		queries.add(id);
	}

	static void endFrame() {
		if (!ON || labels.isEmpty()) return;
		mark("end");
		int[] ids = new int[queries.size()];
		for (int i = 0; i < ids.length; i++) ids[i] = queries.get(i);
		WAITING.add(new Frame(labels, ids));
		labels = new ArrayList<>();
		queries = new ArrayList<>();
		while (WAITING.size() > 3) read(WAITING.poll());
	}

	private static void read(Frame f) {
		long[] t = new long[f.queries.length];
		for (int i = 0; i < t.length; i++) {
			t[i] = GL33C.glGetQueryObjecti64(f.queries[i], GL15C.GL_QUERY_RESULT);
			FREE.add(f.queries[i]);
		}
		for (int i = 0; i + 1 < t.length; i++) {
			double ms = (t[i + 1] - t[i]) / 1e6;
			double[] sum = TOTALS.computeIfAbsent(f.labels.get(i), k -> new double[1]);
			sum[0] += ms;
		}
		frameTotal += (t[t.length - 1] - t[0]) / 1e6;
		if (++frames < REPORT_FRAMES) return;
		StringBuilder line = new StringBuilder();
		TOTALS.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0])).forEach(e -> {
			double avg = e.getValue()[0] / frames;
			if (avg >= 0.05) line.append(String.format(java.util.Locale.ROOT, " | %s %.2f", e.getKey(), avg));
		});
		LOGGER.info("[Afterburner] Pack GPU ms per frame (avg of {}): total {}{}", frames,
			String.format(java.util.Locale.ROOT, "%.2f", frameTotal / frames), line);
		TOTALS.clear();
		frames = 0;
		frameTotal = 0;
	}
}

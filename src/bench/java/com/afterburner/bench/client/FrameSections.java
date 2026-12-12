package com.afterburner.bench.client;

import com.afterburner.bench.Reports;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.profiling.metrics.MetricCategory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.function.Supplier;

public final class FrameSections implements ProfilerFiller {
	public static final FrameSections INSTANCE = new FrameSections();
	public static boolean measuring;
	private static final int DEPTH = 7;

	private final Object2IntOpenHashMap<String> ids = new Object2IntOpenHashMap<>();
	private final HashMap<String, HashMap<String, String>> known = new HashMap<>();
	private final List<String> paths = new ArrayList<>();
	private final String[] stack = new String[64];
	private final long[] started = new long[64];
	private int depth;
	private long tickStart;
	private long[] current = new long[64];
	private final List<long[]> frames = new ArrayList<>();
	private final List<Long> work = new ArrayList<>();
	private final List<Long> starts = new ArrayList<>();
	private long clockAtUptime, uptimeMillis;

	private FrameSections() {
		ids.defaultReturnValue(-1);
	}

	public static void reset() {
		INSTANCE.frames.clear();
		INSTANCE.work.clear();
		INSTANCE.starts.clear();
		INSTANCE.uptimeMillis = java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime();
		INSTANCE.clockAtUptime = System.nanoTime();
	}

	@Override
	public void startTick() {
		depth = 0;
		tickStart = System.nanoTime();
		Arrays.fill(current, 0);
		FrameWaits.frameWaits = 0;
	}

	@Override
	public void endTick() {
		while (depth > 0) pop();
		if (!measuring) return;
		work.add(System.nanoTime() - tickStart - FrameWaits.frameWaits);
		starts.add(tickStart);
		frames.add(Arrays.copyOf(current, paths.size()));
	}

	@Override
	public void push(String name) {
		if (depth < stack.length) {
			stack[depth] = depth == 0 ? name : depth < DEPTH ? path(stack[depth - 1], name) : stack[depth - 1];
			started[depth] = System.nanoTime();
		}
		depth++;
	}

	private String path(String parent, String name) {
		HashMap<String, String> children = known.get(parent);
		if (children == null) known.put(parent, children = new HashMap<>());
		String path = children.get(name);
		if (path == null) children.put(name, path = parent + "." + name);
		return path;
	}

	@Override
	public void push(Supplier<String> name) {
		push(depth < DEPTH ? name.get() : "");
	}

	@Override
	public void pop() {
		if (depth == 0) return;
		depth--;
		if (depth >= stack.length) return;
		if (depth >= DEPTH) return;
		long took = System.nanoTime() - started[depth];
		String path = stack[depth];
		int id = ids.getInt(path);
		if (id < 0) {
			id = paths.size();
			ids.put(path, id);
			paths.add(path);
			if (current.length <= id) current = Arrays.copyOf(current, current.length * 2);
		}
		current[id] += took;
	}

	@Override
	public void popPush(String name) {
		pop();
		push(name);
	}

	@Override
	public void popPush(Supplier<String> name) {
		pop();
		push(name);
	}

	@Override
	public void markForCharting(MetricCategory category) {
	}

	@Override
	public void incrementCounter(String name, int amount) {
	}

	@Override
	public void incrementCounter(Supplier<String> name, int amount) {
	}

	private long[] sortedWork() {
		long[] w = new long[work.size()];
		for (int i = 0; i < w.length; i++) w[i] = work.get(i);
		Arrays.sort(w);
		return w;
	}

	public static double[] fps() {
		long[] w = INSTANCE.sortedWork();
		if (w.length == 0) return new double[3];
		double sum = 0;
		for (long t : w) sum += t;
		return new double[] {1e9 / (sum / w.length), 1e9 / w[(int) Math.min(w.length - 1, Math.floor(w.length * 0.99))],
				1e9 / w[(int) Math.min(w.length - 1, Math.floor(w.length * 0.999))]};
	}

	public static List<String> lines() {
		FrameSections s = INSTANCE;
		int n = s.work.size();
		if (n < 100) return List.of();
		long[] w = s.sortedWork();
		double[] fps = fps();
		List<String> lines = new ArrayList<>();
		lines.add("Without waiting for the graphics card (as on a fast one): work per frame avg " + Reports.f2(1e3 / fps[0]) + " ms, 99% "
				+ Reports.f2(w[(int) (n * 0.99)] / 1e6) + ", 99.9% " + Reports.f2(w[(int) Math.min(n - 1, n * 0.999)] / 1e6) + ", max "
				+ Reports.f2(w[n - 1] / 1e6) + " | FPS " + Reports.f0(fps[0]) + ", 1% low " + Reports.f0(fps[1]) + ", 0.1% low " + Reports.f0(fps[2]));
		long limit = w[(int) (n * 0.99)];
		int paths = s.paths.size();
		double[] all = new double[paths], slow = new double[paths];
		int slowCount = 0;
		for (int f = 0; f < n; f++) {
			long[] t = s.frames.get(f);
			boolean isSlow = s.work.get(f) >= limit;
			if (isSlow) slowCount++;
			for (int p = 0; p < t.length; p++) {
				all[p] += t[p];
				if (isSlow) slow[p] += t[p];
			}
		}
		Integer[] order = new Integer[paths];
		double[] grew = new double[paths];
		for (int p = 0; p < paths; p++) {
			order[p] = p;
			grew[p] = slow[p] / Math.max(1, slowCount) - all[p] / n;
		}
		Arrays.sort(order, (a, b) -> Double.compare(grew[b], grew[a]));
		StringBuilder line = new StringBuilder("Slowest 1% of frames (" + slowCount + ", over " + Reports.f2(limit / 1e6) + " ms of work) spent more than usual in:");
		for (int i = 0; i < Math.min(20, paths); i++) {
			int p = order[i];
			if (grew[p] < 50_000) break;
			line.append("\n  ").append(s.paths.get(p)).append(" +").append(Reports.f2(grew[p] / 1e6)).append(" ms (usually ")
					.append(Reports.f2(all[p] / n / 1e6)).append(")");
		}
		lines.add(line.toString());
		Integer[] byTime = new Integer[n];
		for (int f = 0; f < n; f++) byTime[f] = f;
		Arrays.sort(byTime, (a, b) -> Long.compare(s.work.get(b), s.work.get(a)));
		for (int i = 0; i < Math.min(3, n); i++) {
			int f = byTime[i];
			long[] t = s.frames.get(f);
			Integer[] big = new Integer[t.length];
			for (int p = 0; p < t.length; p++) big[p] = p;
			Arrays.sort(big, (a, b) -> Long.compare(t[b], t[a]));
			StringBuilder longest = new StringBuilder("Long frame " + (f + 1) + " of " + n + " at " + s.uptime(f) + " ms: " + Reports.f2(s.work.get(f) / 1e6) + " ms of work");
			for (int k = 0; k < Math.min(12, t.length); k++) {
				longest.append("\n  ").append(s.paths.get(big[k])).append(" ").append(Reports.f2(t[big[k]] / 1e6)).append(" ms");
			}
			lines.add(longest.toString());
		}
		int fill = s.ids.getInt("frame.render.world.level.setupFrameGraph.afterburnerFill");
		if (fill >= 0) {
			long[] fills = new long[n];
			for (int f = 0; f < n; f++) fills[f] = fill < s.frames.get(f).length ? s.frames.get(f)[fill] : 0;
			byTime = new Integer[n];
			for (int f = 0; f < n; f++) byTime[f] = f;
			Arrays.sort(byTime, (a, b) -> Long.compare(fills[b], fills[a]));
			for (int i = 0; i < Math.min(8, n); i++) {
				lines.add("Long fill at " + s.uptime(byTime[i]) + " ms: " + Reports.f2(fills[byTime[i]] / 1e6) + " ms, frame "
						+ Reports.f2(s.work.get(byTime[i]) / 1e6) + " ms");
			}
		}
		return lines;
	}

	public static String describe(long startNanos, int sections) {
		FrameSections s = INSTANCE;
		int n = s.starts.size();
		if (n == 0) return null;
		int lo = 0, hi = n - 1;
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			if (s.starts.get(mid) <= startNanos) lo = mid;
			else hi = mid - 1;
		}
		int f = lo;
		if (f + 1 < n && Math.abs(s.starts.get(f + 1) - startNanos) < Math.abs(s.starts.get(f) - startNanos)) f++;
		if (Math.abs(s.starts.get(f) - startNanos) > 5_000_000L) return null;
		long[] t = s.frames.get(f);
		Integer[] big = new Integer[t.length];
		for (int p = 0; p < t.length; p++) big[p] = p;
		Arrays.sort(big, (a, b) -> Long.compare(t[b], t[a]));
		StringBuilder out = new StringBuilder("at uptime " + s.uptime(f) + " ms, " + Reports.f2(s.work.get(f) / 1e6) + " ms of work:");
		for (int k = 0; k < Math.min(sections, t.length); k++) {
			if (t[big[k]] < 200_000) break;
			out.append(" ").append(s.paths.get(big[k])).append(" ").append(Reports.f2(t[big[k]] / 1e6)).append(";");
		}
		return out.toString();
	}

	private long uptime(int f) {
		return uptimeMillis + (starts.get(f) - clockAtUptime) / 1_000_000;
	}
}

package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.world.level.biome.Climate;

public final class ClimateIndex {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkClimate");
	public static final boolean BUFFERS = !"false".equals(System.getProperty("afterburner.biomeBuffers"));
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	private static final int DIMS = 7;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-climate-check"));
	}

	private final long[] bounds;
	private final int[] first, end;
	private final int[] kids;
	private final int[] leafNode;
	private final Object[] values, leaves;
	private final ThreadLocal<Object> lastResult;

	private ClimateIndex(long[] bounds, int[] first, int[] end, int[] kids, int[] leafNode, Object[] values, Object[] leaves, ThreadLocal<Object> lastResult) {
		this.bounds = bounds;
		this.first = first;
		this.end = end;
		this.kids = kids;
		this.leafNode = leafNode;
		this.values = values;
		this.leaves = leaves;
		this.lastResult = lastResult;
	}

	@SuppressWarnings("unchecked")
	public static ClimateIndex of(Climate.ParameterList<?> list) {
		try {
			Climate.RTree<?> tree = list.index;
			Climate.RTree.Node<?> root = tree.root;
			ThreadLocal<Object> lastResult = (ThreadLocal<Object>) (ThreadLocal<?>) tree.lastResult;
			Builder b = new Builder();
			b.add(root);
			int n = b.nodes.size();
			long[] bounds = new long[n * DIMS * 2];
			int[] first = new int[n], end = new int[n];
			List<Integer> kids = new ArrayList<>();
			List<Integer> leafNode = new ArrayList<>();
			List<Object> values = new ArrayList<>(), leaves = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				Climate.RTree.Node<?> node = b.nodes.get(i);
				Climate.Parameter[] space = node.parameterSpace;
				if (space.length != DIMS) return null;
				for (int d = 0; d < DIMS; d++) {
					bounds[(i * DIMS + d) * 2] = space[d].min();
					bounds[(i * DIMS + d) * 2 + 1] = space[d].max();
				}
				Climate.RTree.Node<?>[] children = Builder.children(node);
				if (children == null) {
					first[i] = -1;
					end[i] = leaves.size();
					((ClimateLeaf) node).afterburner$setIndex(leaves.size());
					leafNode.add(i);
					leaves.add(node);
					values.add(((Climate.RTree.Leaf<?>) node).value);
				} else {
					first[i] = kids.size();
					for (Climate.RTree.Node<?> child : children) kids.add(b.number.get(child));
					end[i] = kids.size();
				}
			}
			return new ClimateIndex(bounds, first, end, kids.stream().mapToInt(Integer::intValue).toArray(),
					leafNode.stream().mapToInt(Integer::intValue).toArray(), values.toArray(), leaves.toArray(), lastResult);
		} catch (RuntimeException | LinkageError e) {
			Afterburner.LOGGER.warn("Faster biome search is off: the game's biome tree isn't as expected ({})", e.toString());
			return null;
		}
	}

	private static final class Scratch {
		final long[] target = new long[DIMS];
		int found;
	}

	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	public Object search(Climate.TargetPoint point) {
		return search(point.temperature(), point.humidity(), point.continentalness(), point.erosion(), point.depth(), point.weirdness());
	}

	public Object search(float temperature, float humidity, float continentalness, float erosion, float depth, float weirdness) {
		return search(Climate.quantizeCoord(temperature), Climate.quantizeCoord(humidity), Climate.quantizeCoord(continentalness),
				Climate.quantizeCoord(erosion), Climate.quantizeCoord(depth), Climate.quantizeCoord(weirdness));
	}

	public Object search(long temperature, long humidity, long continentalness, long erosion, long depth, long weirdness) {
		Scratch scratch = SCRATCH.get();
		long[] target = scratch.target;
		target[0] = temperature;
		target[1] = humidity;
		target[2] = continentalness;
		target[3] = erosion;
		target[4] = depth;
		target[5] = weirdness;
		target[6] = 0L;
		Object last = lastResult.get();
		int start = last == null ? -1 : ((ClimateLeaf) last).afterburner$index();
		long startDistance = start < 0 ? Long.MAX_VALUE : distance(leafNode[start], target, Long.MAX_VALUE);
		scratch.found = start;
		if (first[0] < 0) scratch.found = end[0];
		else search(0, target, scratch, startDistance);
		int found = scratch.found;
		lastResult.set(leaves[found]);
		return values[found];
	}

	private long search(int node, long[] target, Scratch scratch, long minDistance) {
		for (int k = first[node], stop = end[node]; k < stop; k++) {
			int child = kids[k];
			long childDistance = distance(child, target, minDistance);
			if (minDistance > childDistance) {
				long leafDistance;
				if (first[child] < 0) {
					scratch.found = end[child];
					leafDistance = childDistance;
				} else {
					leafDistance = search(child, target, scratch, minDistance);
				}
				if (minDistance > leafDistance) minDistance = leafDistance;
			}
		}
		return minDistance;
	}

	private long distance(int node, long[] target, long stop) {
		long distance = 0L;
		int at = node * DIMS * 2;
		for (int d = 0; d < DIMS; d++, at += 2) {
			long t = target[d];
			long above = t - bounds[at + 1];
			long below = bounds[at] - t;
			long off = above > 0L ? above : Math.max(below, 0L);
			distance += off * off;
			if (distance >= stop) return distance;
		}
		return distance;
	}

	public Object last() {
		return lastResult.get();
	}

	public void restore(Object leaf) {
		lastResult.set(leaf);
	}

	public static void compare(Object ours, Object vanilla) {
		CHECKED.incrementAndGet();
		if (ours != vanilla && DIFFERENT.incrementAndGet() <= 5) Afterburner.LOGGER.warn("Biome search check: got {}, vanilla {}", ours, vanilla);
	}

	public static String summary() {
		return "biome search check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different";
	}

	private static final class Builder {
		final List<Climate.RTree.Node<?>> nodes = new ArrayList<>();
		final java.util.IdentityHashMap<Object, Integer> number = new java.util.IdentityHashMap<>();

		void add(Climate.RTree.Node<?> node) {
			number.put(node, nodes.size());
			nodes.add(node);
			Climate.RTree.Node<?>[] kids = children(node);
			if (kids != null) for (Climate.RTree.Node<?> kid : kids) add(kid);
		}

		static Climate.RTree.Node<?>[] children(Climate.RTree.Node<?> node) {
			return node instanceof Climate.RTree.SubTree<?> sub ? sub.children : null;
		}
	}
}

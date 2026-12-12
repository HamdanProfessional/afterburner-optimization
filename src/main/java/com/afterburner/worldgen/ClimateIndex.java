package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.world.level.biome.Climate;

public final class ClimateIndex {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkClimate");
	public static final boolean BUFFERS = !"false".equals(System.getProperty("afterburner.biomeBuffers"));
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	private static final int DIMS = 7;
	private static final int STRIDE = 16;
	private static final int FIRST = 2 * DIMS;
	private static final int END = FIRST + 1;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-climate-check"));
	}

	private final int[] nodes;
	private final int[] leafNode;
	private final Object[] values, leaves;
	private final ThreadLocal<Object> lastResult;

	private ClimateIndex(int[] nodes, int[] leafNode, Object[] values, Object[] leaves, ThreadLocal<Object> lastResult) {
		this.nodes = nodes;
		this.leafNode = leafNode;
		this.values = values;
		this.leaves = leaves;
		this.lastResult = lastResult;
	}

	@SuppressWarnings("unchecked")
	public static ClimateIndex of(Climate.ParameterList<?> list) {
		try {
			Object tree = field(Climate.ParameterList.class, "index").get(list);
			Class<?> treeClass = tree.getClass();
			Object root = field(treeClass, "root").get(tree);
			ThreadLocal<Object> lastResult = (ThreadLocal<Object>) field(treeClass, "lastResult").get(tree);
			Builder b = new Builder();
			b.add(root);
			int n = b.nodes.size();
			int[] nodes = new int[n * STRIDE];
			List<Integer> leafNode = new ArrayList<>();
			List<Object> values = new ArrayList<>(), leaves = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				Object node = b.nodes.get(i);
				int at = i * STRIDE;
				Climate.Parameter[] space = (Climate.Parameter[]) b.space.get(node.getClass()).get(node);
				if (space.length != DIMS) return null;
				for (int d = 0; d < DIMS; d++) {
					long min = space[d].min(), max = space[d].max();
					if (min != (int) min || max != (int) max) {
						Afterburner.LOGGER.warn("Faster biome search is off: a biome climate range ({} to {}) is too wide to pack", min, max);
						return null;
					}
					nodes[at + 2 * d] = (int) min;
					nodes[at + 2 * d + 1] = (int) max;
				}
				Object[] children = b.children(node);
				if (children == null) {
					nodes[at + FIRST] = -1;
					nodes[at + END] = leaves.size();
					((ClimateLeaf) node).afterburner$setIndex(leaves.size());
					leafNode.add(i);
					leaves.add(node);
					values.add(b.value(node));
				} else if (children.length == 0) {
					nodes[at + FIRST] = 0;
					nodes[at + END] = 0;
				} else {
					int firstChild = b.number.get(children[0]);
					for (int k = 1; k < children.length; k++) {
						if (b.number.get(children[k]) != firstChild + k) return null;
					}
					nodes[at + FIRST] = firstChild;
					nodes[at + END] = firstChild + children.length;
				}
			}
			return new ClimateIndex(nodes, leafNode.stream().mapToInt(Integer::intValue).toArray(), values.toArray(), leaves.toArray(), lastResult);
		} catch (ReflectiveOperationException | RuntimeException e) {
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
		if (nodes[FIRST] < 0) scratch.found = nodes[END];
		else search(0, target, scratch, startDistance);
		int found = scratch.found;
		lastResult.set(leaves[found]);
		return values[found];
	}

	private long search(int node, long[] target, Scratch scratch, long minDistance) {
		int[] nodes = this.nodes;
		int at = node * STRIDE;
		for (int child = nodes[at + FIRST], stop = nodes[at + END]; child < stop; child++) {
			long childDistance = distance(child, target, minDistance);
			if (minDistance > childDistance) {
				int childAt = child * STRIDE;
				long leafDistance;
				if (nodes[childAt + FIRST] < 0) {
					scratch.found = nodes[childAt + END];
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
		int[] nodes = this.nodes;
		long distance = 0L;
		int at = node * STRIDE;
		for (int d = 0; d < DIMS; d++, at += 2) {
			long t = target[d];
			long above = t - nodes[at + 1];
			long below = nodes[at] - t;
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

	private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
		for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
			try {
				Field f = c.getDeclaredField(name);
				f.setAccessible(true);
				return f;
			} catch (NoSuchFieldException ignored) {
			}
		}
		throw new NoSuchFieldException(owner.getName() + "." + name);
	}

	private static final class Builder {
		final List<Object> nodes = new ArrayList<>();
		final java.util.IdentityHashMap<Object, Integer> number = new java.util.IdentityHashMap<>();
		final ClassValue<Field> space = fieldValue("parameterSpace");
		final ClassValue<Field> children = fieldValue("children");
		final ClassValue<Field> value = fieldValue("value");

		void add(Object root) throws ReflectiveOperationException {
			number.put(root, 0);
			nodes.add(root);
			for (int i = 0; i < nodes.size(); i++) {
				Object[] kids = children(nodes.get(i));
				if (kids == null) continue;
				for (Object kid : kids) {
					number.put(kid, nodes.size());
					nodes.add(kid);
				}
			}
		}

		Object[] children(Object node) throws ReflectiveOperationException {
			if (node instanceof ClimateLeaf) return null;
			Field f = children.get(node.getClass());
			if (f == null) throw new NoSuchFieldException(node.getClass().getName() + ".children");
			return (Object[]) f.get(node);
		}

		Object value(Object node) throws ReflectiveOperationException {
			Field f = value.get(node.getClass());
			if (f == null) throw new NoSuchFieldException(node.getClass().getName() + ".value");
			return f.get(node);
		}

		private static ClassValue<Field> fieldValue(String name) {
			return new ClassValue<>() {
				@Override
				protected Field computeValue(Class<?> type) {
					try {
						return field(type, name);
					} catch (NoSuchFieldException e) {
						return null;
					}
				}
			};
		}
	}
}

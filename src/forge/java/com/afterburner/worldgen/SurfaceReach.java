package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public final class SurfaceReach {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.surfaceRuleCheck");
	public static final boolean TIME = Boolean.getBoolean("afterburner.surfaceTime");
	private static final AtomicLong TIMED_NANOS = new AtomicLong(), TIMED_CHUNKS = new AtomicLong(), PLAN_NANOS = new AtomicLong();
	private static final AtomicLong POSITIONS = new AtomicLong(), LEFT_OUT = new AtomicLong(), WHOLE_SKIPS = new AtomicLong();
	private static final AtomicLong NON_NULL = new AtomicLong(), DIFFERENT = new AtomicLong(), CHUNKS = new AtomicLong(), GAVE_UP = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-surface-rule-check"));
		if (TIME) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info("Surface pass time: {} chunks, {} ms thread CPU in total, {} ms of it planning", TIMED_CHUNKS.get(), TIMED_NANOS.get() / 1_000_000, PLAN_NANOS.get() / 1_000_000), "afterburner-surface-time"));
	}

	public interface Levels {
		int afterburner$minSurfaceLevel();
	}

	public static long cpuNow() {
		return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
	}

	public static void timed(long startedAt) {
		TIMED_NANOS.addAndGet(cpuNow() - startedAt);
		TIMED_CHUNKS.incrementAndGet();
	}

	private SurfaceReach() {
	}

	public static String summary() {
		return "Surface rule check: " + CHUNKS.get() + " chunks, " + GAVE_UP.get() + " not analysed, " + POSITIONS.get() + " positions, "
				+ LEFT_OUT.get() + " parts left out, " + WHOLE_SKIPS.get() + " positions with nothing to try, " + NON_NULL.get()
				+ " blocks a left-out part would have given (must be 0), " + DIFFERENT.get() + " results different from vanilla (must be 0)";
	}

	static final class Unknown extends RuntimeException {
		static final Unknown INSTANCE = new Unknown();

		private Unknown() {
			super(null, null, false, false);
		}
	}

	public static final class Analysis {
		private final int minY;
		private final int size;
		private final WorldGenerationContext generation;
		private final boolean aboveIsFalse;
		private final IdentityHashMap<Object, BitSet> rules = new IdentityHashMap<>();
		private final IdentityHashMap<Object, BitSet[]> conditions = new IdentityHashMap<>();

		public Analysis(int minY, int size, WorldGenerationContext generation, boolean aboveIsFalse) {
			this.minY = minY;
			this.size = size;
			this.generation = generation;
			this.aboveIsFalse = aboveIsFalse;
		}

		private BitSet all() {
			BitSet set = new BitSet(size);
			set.set(0, size);
			return set;
		}

		private BitSet none() {
			return new BitSet(size);
		}

		public BitSet can(SurfaceRules.RuleSource rule) {
			BitSet known = rules.get(rule);
			if (known != null) return known;
			BitSet result;
			if (rule instanceof SurfaceRules.BlockRuleSource || rule == SurfaceRules.Bandlands.INSTANCE) {
				result = all();
			} else if (rule instanceof SurfaceRules.SequenceRuleSource sequence) {
				result = none();
				for (SurfaceRules.RuleSource child : sequence.sequence()) result.or(can(child));
			} else if (rule instanceof SurfaceRules.TestRuleSource test) {
				result = (BitSet) condition(test.ifTrue())[0].clone();
				result.and(can(test.thenRun()));
			} else {
				throw Unknown.INSTANCE;
			}
			rules.put(rule, result);
			return result;
		}

		public BitSet[] condition(SurfaceRules.ConditionSource condition) {
			BitSet[] known = conditions.get(condition);
			if (known != null) return known;
			BitSet[] result;
			if (condition instanceof SurfaceRules.NotConditionSource not) {
				BitSet[] inner = condition(not.target());
				result = new BitSet[] {inner[1], inner[0]};
			} else if (condition == SurfaceRules.AbovePreliminarySurface.INSTANCE) {
				result = aboveIsFalse ? new BitSet[] {none(), all()} : eitherWay();
			} else if (condition instanceof SurfaceRules.YConditionSource y) {
				if (!y.addStoneDepth() && y.surfaceDepthMultiplier() == 0) {
					int anchor = y.anchor().resolveY(generation);
					BitSet atOrAbove = none();
					BitSet below = none();
					for (int i = 0; i < size; i++) (minY + i >= anchor ? atOrAbove : below).set(i);
					result = new BitSet[] {atOrAbove, below};
				} else {
					result = eitherWay();
				}
			} else if (condition instanceof SurfaceRules.VerticalGradientConditionSource gradient) {
				int trueAtAndBelow = gradient.trueAtAndBelow().resolveY(generation);
				int falseAtAndAbove = gradient.falseAtAndAbove().resolveY(generation);
				BitSet canBeTrue = none();
				BitSet canBeFalse = none();
				for (int i = 0; i < size; i++) {
					int y = minY + i;
					if (y <= trueAtAndBelow) canBeTrue.set(i);
					else if (y >= falseAtAndAbove) canBeFalse.set(i);
					else {
						canBeTrue.set(i);
						canBeFalse.set(i);
					}
				}
				result = new BitSet[] {canBeTrue, canBeFalse};
			} else if (condition instanceof SurfaceRules.BiomeConditionSource || condition instanceof SurfaceRules.WaterConditionSource
					|| condition instanceof SurfaceRules.StoneDepthCheck || condition instanceof SurfaceRules.NoiseThresholdConditionSource
					|| condition == SurfaceRules.Steep.INSTANCE || condition == SurfaceRules.Hole.INSTANCE || condition == SurfaceRules.Temperature.INSTANCE) {
				result = eitherWay();
			} else {
				throw Unknown.INSTANCE;
			}
			conditions.put(condition, result);
			return result;
		}

		private BitSet[] eitherWay() {
			return new BitSet[] {all(), all()};
		}
	}

	public static final class Plan {
		final int minY;
		final int[] free;
		final int[] below;
		final int count;

		Plan(int minY, int[] free, int[] below, int count) {
			this.minY = minY;
			this.free = free;
			this.below = below;
			this.count = count;
		}

		boolean useful() {
			int all = count == 32 ? -1 : (1 << count) - 1;
			for (int i = 0; i < free.length; i++) {
				if (free[i] != all || below[i] != all) return true;
			}
			return false;
		}
	}

	public static List<SurfaceRules.RuleSource> parts(SurfaceRules.RuleSource root) {
		if (root instanceof SurfaceRules.SequenceRuleSource sequence && sequence.sequence().size() > 1) return sequence.sequence();
		List<SurfaceRules.RuleSource> single = new ArrayList<>(1);
		single.add(root);
		return single;
	}

	public static @Nullable Plan plan(List<SurfaceRules.RuleSource> parts, int minY, int size, WorldGenerationContext generation) {
		if (parts.size() > 32 || size <= 0) return null;
		try {
			Analysis free = new Analysis(minY, size, generation, false);
			Analysis below = new Analysis(minY, size, generation, true);
			int[] freeMask = new int[size];
			int[] belowMask = new int[size];
			for (int p = 0; p < parts.size(); p++) {
				BitSet f = free.can(parts.get(p));
				BitSet b = below.can(parts.get(p));
				for (int i = f.nextSetBit(0); i >= 0; i = f.nextSetBit(i + 1)) freeMask[i] |= 1 << p;
				for (int i = b.nextSetBit(0); i >= 0; i = b.nextSetBit(i + 1)) belowMask[i] |= 1 << p;
			}
			return new Plan(minY, freeMask, belowMask, parts.size());
		} catch (RuntimeException unknown) {
			return null;
		}
	}

	public static SurfaceRules.@Nullable SurfaceRule compile(SurfaceRules.RuleSource root, SurfaceRules.Context context, int minY, int height, WorldGenerationContext generation) {
		long planStart = TIME ? cpuNow() : 0L;
		List<SurfaceRules.RuleSource> parts = parts(root);
		Plan plan = plan(parts, minY, height, generation);
		if (TIME) PLAN_NANOS.addAndGet(cpuNow() - planStart);
		if (CHECK) CHUNKS.incrementAndGet();
		if (plan == null) {
			if (CHECK) GAVE_UP.incrementAndGet();
			return null;
		}
		if (!plan.useful() && !CHECK) return null;
		SurfaceRules.SurfaceRule[] compiled = new SurfaceRules.SurfaceRule[parts.size()];
		for (int i = 0; i < compiled.length; i++) compiled[i] = parts.get(i).apply(context);
		return new Pruned(plan, compiled, (Levels) (Object) context);
	}

	private static final class Pruned implements SurfaceRules.SurfaceRule {
		private final Plan plan;
		private final SurfaceRules.SurfaceRule[] parts;
		private final Levels levels;
		private final int allParts;

		Pruned(Plan plan, SurfaceRules.SurfaceRule[] parts, Levels levels) {
			this.plan = plan;
			this.parts = parts;
			this.levels = levels;
			this.allParts = parts.length == 32 ? -1 : (1 << parts.length) - 1;
		}

		@Override
		public @Nullable BlockState tryApply(int blockX, int blockY, int blockZ) {
			int index = blockY - plan.minY;
			if (index < 0 || index >= plan.free.length) return run(allParts, blockX, blockY, blockZ);
			int mask = plan.free[index];
			int belowMask = plan.below[index];
			if (belowMask != mask && blockY < levels.afterburner$minSurfaceLevel()) mask = belowMask;
			if (!CHECK) return run(mask, blockX, blockY, blockZ);
			return check(mask, blockX, blockY, blockZ);
		}

		private @Nullable BlockState run(int mask, int blockX, int blockY, int blockZ) {
			for (int left = mask; left != 0; left &= left - 1) {
				BlockState state = parts[Integer.numberOfTrailingZeros(left)].tryApply(blockX, blockY, blockZ);
				if (state != null) return state;
			}
			return null;
		}

		private @Nullable BlockState check(int mask, int blockX, int blockY, int blockZ) {
			POSITIONS.incrementAndGet();
			int leftOut = allParts & ~mask;
			if (leftOut != 0) LEFT_OUT.incrementAndGet();
			if (mask == 0) WHOLE_SKIPS.incrementAndGet();
			BlockState pruned = run(mask, blockX, blockY, blockZ);
			BlockState vanilla = run(allParts, blockX, blockY, blockZ);
			for (int left = leftOut; left != 0; left &= left - 1) {
				int part = Integer.numberOfTrailingZeros(left);
				BlockState state = parts[part].tryApply(blockX, blockY, blockZ);
				if (state != null && NON_NULL.incrementAndGet() <= 5) {
					Afterburner.LOGGER.warn("Surface rule check: part {} left out at {} {} {} would give {}", part, blockX, blockY, blockZ, state);
				}
			}
			if (pruned != vanilla && DIFFERENT.incrementAndGet() <= 5) {
				Afterburner.LOGGER.warn("Surface rule check: at {} {} {} got {}, vanilla {}", blockX, blockY, blockZ, pruned, vanilla);
			}
			long done = POSITIONS.get();
			if (done % 20_000_000L == 0) Afterburner.LOGGER.info("[Afterburner] {}", summary());
			return vanilla;
		}
	}
}

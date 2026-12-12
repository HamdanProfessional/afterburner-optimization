package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.TilingMode;
import net.minecraft.world.level.levelgen.densityfunction.generator.ConstantFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.RangeChoiceFunction;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.AbovePreliminarySurfaceCondition;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.condition.HoleCondition;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NoiseThresholdCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;
import net.minecraft.world.level.levelgen.material.condition.SteepCondition;
import net.minecraft.world.level.levelgen.material.condition.StoneDepthCondition;
import net.minecraft.world.level.levelgen.material.condition.TemperatureCondition;
import net.minecraft.world.level.levelgen.material.condition.VerticalGradientCondition;
import net.minecraft.world.level.levelgen.material.condition.WaterCondition;
import net.minecraft.world.level.levelgen.material.condition.YCondition;
import net.minecraft.world.level.levelgen.material.rule.BandlandsRule;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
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
		private final @Nullable Set<Holder<Biome>> possibleBiomes;
		private final boolean aboveIsFalse;
		private final IdentityHashMap<Object, BitSet> rules = new IdentityHashMap<>();
		private final IdentityHashMap<Object, BitSet[]> conditions = new IdentityHashMap<>();

		public Analysis(int minY, int size, WorldGenerationContext generation, @Nullable Set<Holder<Biome>> possibleBiomes, boolean aboveIsFalse) {
			this.minY = minY;
			this.size = size;
			this.generation = generation;
			this.possibleBiomes = possibleBiomes;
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

		public BitSet can(MaterialRule rule) {
			BitSet known = rules.get(rule);
			if (known != null) return known;
			BitSet result;
			Class<?> type = rule.getClass();
			if (type == MaterialRule.HolderHolder.class) {
				result = can(((MaterialRule.HolderHolder) rule).holder().value());
			} else if (type == BlockRule.class || type == BandlandsRule.class) {
				result = all();
			} else if (type == SequenceRule.class) {
				result = none();
				for (MaterialRule child : ((SequenceRule) rule).sequence()) result.or(can(child));
			} else if (type == ConditionRule.class) {
				ConditionRule conditional = (ConditionRule) rule;
				result = (BitSet) condition(conditional.ifTrue())[0].clone();
				result.and(can(conditional.thenRun()));
			} else if (type == OreVeinRule.class) {
				result = oreVein((OreVeinRule) rule);
			} else {
				throw Unknown.INSTANCE;
			}
			rules.put(rule, result);
			return result;
		}

		private BitSet oreVein(OreVeinRule vein) {
			if (SharedConstants.DEBUG_ORE_VEINS) return all();
			if (SharedConstants.DEBUG_DISABLE_ORE_VEINS) return none();
			BitSet result = none();
			for (int i = 0; i < size; i++) {
				if (!notAbove0(vein.density(), minY + i, 0)) result.set(i);
			}
			return result;
		}

		public BitSet[] condition(MaterialCondition condition) {
			BitSet[] known = conditions.get(condition);
			if (known != null) return known;
			BitSet[] result;
			Class<?> type = condition.getClass();
			if (type == MaterialCondition.HolderHolder.class) {
				result = condition(((MaterialCondition.HolderHolder) condition).holder().value());
			} else if (type == NotCondition.class) {
				BitSet[] inner = condition(((NotCondition) condition).target());
				result = new BitSet[] {inner[1], inner[0]};
			} else if (type == AbovePreliminarySurfaceCondition.class) {
				result = aboveIsFalse ? new BitSet[] {none(), all()} : eitherWay();
			} else if (type == BiomeCondition.class) {
				result = biome((BiomeCondition) condition);
			} else if (type == YCondition.class) {
				YCondition y = (YCondition) condition;
				if (!y.addStoneDepth() && y.surfaceDepthMultiplier() == 0) {
					int anchor = y.anchor().resolveY(generation);
					BitSet atOrAbove = none();
					BitSet below = none();
					for (int i = 0; i < size; i++) (minY + i >= anchor ? atOrAbove : below).set(i);
					result = new BitSet[] {atOrAbove, below};
				} else {
					result = eitherWay();
				}
			} else if (type == VerticalGradientCondition.class) {
				VerticalGradientCondition gradient = (VerticalGradientCondition) condition;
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
			} else if (type == WaterCondition.class || type == StoneDepthCondition.class || type == NoiseThresholdCondition.class
					|| type == SteepCondition.class || type == HoleCondition.class || type == TemperatureCondition.class) {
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

		private BitSet[] biome(BiomeCondition condition) {
			if (possibleBiomes != null) {
				HolderSet<Biome> wanted = condition.biomes();
				boolean neverMatch = true;
				for (Holder<Biome> biome : wanted) {
					if (possibleBiomes.contains(biome)) {
						neverMatch = false;
						break;
					}
				}
				if (neverMatch) return new BitSet[] {none(), all()};
				boolean alwaysMatch = true;
				for (Holder<Biome> possible : possibleBiomes) {
					if (!wanted.contains(possible)) {
						alwaysMatch = false;
						break;
					}
				}
				if (alwaysMatch) return new BitSet[] {all(), none()};
			}
			return eitherWay();
		}

		private boolean notAbove0(DensityFunction function, int y, int depth) {
			if (depth > 32) return false;
			if (function instanceof ConstantFunction constant) return constant.value() <= 0.0F;
			if (function instanceof DensityFunctions.HolderHolder holder) return notAbove0(holder.function().value(), y, depth + 1);
			if (function instanceof RangeChoiceFunction choice) {
				float v = heightValue(choice.input(), y, 0);
				if (!Float.isNaN(v)) {
					boolean in = v >= choice.minInclusive() && v < choice.maxExclusive();
					return notAbove0(in ? choice.whenInRange() : choice.whenOutOfRange(), y, depth + 1);
				}
				return notAbove0(choice.whenInRange(), y, depth + 1) && notAbove0(choice.whenOutOfRange(), y, depth + 1);
			}
			return false;
		}

		static float heightValue(DensityFunction function, int y, int depth) {
			if (depth > 32) return Float.NaN;
			if (function instanceof ConstantFunction constant) return constant.value();
			if (function instanceof DensityFunctions.HolderHolder holder) return heightValue(holder.function().value(), y, depth + 1);
			if (function instanceof GradientFunction gradient && gradient.tiling() == TilingMode.CLAMP_TO_EDGE
					&& gradient.axis() == net.minecraft.core.Direction.Axis.Y) {
				int from = gradient.fromCoordinate();
				int to = gradient.toCoordinate();
				int range = to - from;
				if (range == 0) return Float.NaN;
				float factor = (gradient.toValue() - gradient.fromValue()) / range;
				int relative = Math.max(Math.min(from, to), Math.min(y, Math.max(from, to))) - from;
				return gradient.fromValue() + relative * factor;
			}
			return Float.NaN;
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

	public static List<MaterialRule> parts(MaterialRule root) {
		MaterialRule rule = root;
		while (rule.getClass() == MaterialRule.HolderHolder.class) rule = ((MaterialRule.HolderHolder) rule).holder().value();
		if (rule.getClass() == SequenceRule.class && ((SequenceRule) rule).sequence().size() > 1) return ((SequenceRule) rule).sequence();
		List<MaterialRule> single = new ArrayList<>(1);
		single.add(rule);
		return single;
	}

	public static @Nullable Plan plan(List<MaterialRule> parts, int minY, int size, WorldGenerationContext generation, @Nullable Set<Holder<Biome>> possibleBiomes) {
		if (parts.size() > 32 || size <= 0) return null;
		try {
			Analysis free = new Analysis(minY, size, generation, possibleBiomes, false);
			Analysis below = new Analysis(minY, size, generation, possibleBiomes, true);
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

	public static final boolean PLAN_CHECK = Boolean.getBoolean("afterburner.checkAllocCuts");
	private static final AtomicLong PLAN_HITS = new AtomicLong(), PLAN_MISSES = new AtomicLong(), PLAN_DIFFERENT = new AtomicLong();
	private static final int PLAN_CACHE_MAX = 64;
	private static final java.util.concurrent.ConcurrentHashMap<PlanKey, Optional<Plan>> PLANS = new java.util.concurrent.ConcurrentHashMap<>();

	static {
		if (PLAN_CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(planSummary()), "afterburner-plan-check"));
	}

	private static final class PlanKey {
		final Object root;
		final int minY, size, genMin, genDepth, seaLevel;
		final @Nullable Set<Holder<Biome>> biomes;
		final int flags;
		final int hash;

		PlanKey(Object root, int minY, int size, WorldGenerationContext generation, @Nullable Set<Holder<Biome>> biomes) {
			this.root = root;
			this.minY = minY;
			this.size = size;
			this.genMin = generation.getMinGenY();
			this.genDepth = generation.getGenDepth();
			this.seaLevel = generation.seaLevel();
			this.biomes = biomes;
			this.flags = (SharedConstants.DEBUG_ORE_VEINS ? 1 : 0) | (SharedConstants.DEBUG_DISABLE_ORE_VEINS ? 2 : 0);
			int h = System.identityHashCode(root);
			h = h * 31 + minY;
			h = h * 31 + size;
			h = h * 31 + genMin;
			h = h * 31 + genDepth;
			h = h * 31 + seaLevel;
			h = h * 31 + flags;
			h = h * 31 + (biomes == null ? -1 : biomes.hashCode());
			this.hash = h;
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object o) {
			if (!(o instanceof PlanKey k)) return false;
			return hash == k.hash && root == k.root && minY == k.minY && size == k.size && genMin == k.genMin && genDepth == k.genDepth
					&& seaLevel == k.seaLevel && flags == k.flags && Objects.equals(biomes, k.biomes);
		}
	}

	private static @Nullable Plan cachedPlan(MaterialRule root, List<MaterialRule> parts, int minY, int size, WorldGenerationContext generation,
			@Nullable Set<Holder<Biome>> possibleBiomes) {
		PlanKey lookup = new PlanKey(root, minY, size, generation, possibleBiomes);
		Optional<Plan> found = PLANS.get(lookup);
		if (found != null) {
			if (PLAN_CHECK) {
				long hits = PLAN_HITS.incrementAndGet();
				Plan again = plan(parts, minY, size, generation, possibleBiomes);
				if (!samePlan(found.orElse(null), again) && PLAN_DIFFERENT.incrementAndGet() <= 5) {
					Afterburner.LOGGER.warn("Plan cache check: a kept plan differs from a fresh one (minY {} size {})", minY, size);
				}
				if (hits % 100 == 0) Afterburner.LOGGER.info("[Afterburner] {}", planSummary());
			}
			return found.orElse(null);
		}
		Plan made = plan(parts, minY, size, generation, possibleBiomes);
		PLAN_MISSES.incrementAndGet();
		if (PLANS.size() >= PLAN_CACHE_MAX) PLANS.clear();
		PLANS.put(new PlanKey(root, minY, size, generation, possibleBiomes == null ? null : Set.copyOf(possibleBiomes)), Optional.ofNullable(made));
		return made;
	}

	private static boolean samePlan(@Nullable Plan a, @Nullable Plan b) {
		if (a == null || b == null) return a == b;
		return a.minY == b.minY && a.count == b.count && Arrays.equals(a.free, b.free) && Arrays.equals(a.below, b.below);
	}

	public static String planSummary() {
		return "Plan cache check: " + PLAN_HITS.get() + " plans taken from the cache and compared, " + PLAN_DIFFERENT.get() + " different (must be 0), " + PLAN_MISSES.get() + " worked out";
	}

	public static @Nullable RuleEvaluator compile(MaterialRule root, MaterialRuleContext context, int minY, int maxY, WorldGenerationContext generation,
			@Nullable Set<Holder<Biome>> possibleBiomes) {
		long planStart = TIME ? cpuNow() : 0L;
		List<MaterialRule> parts = parts(root);
		Plan plan = Features.ALLOC_CUTS.enabled() ? cachedPlan(root, parts, minY, maxY - minY + 1, generation, possibleBiomes)
				: plan(parts, minY, maxY - minY + 1, generation, possibleBiomes);
		if (TIME) PLAN_NANOS.addAndGet(cpuNow() - planStart);
		if (CHECK) CHUNKS.incrementAndGet();
		if (plan == null) {
			if (CHECK) GAVE_UP.incrementAndGet();
			return null;
		}
		if (!plan.useful() && !CHECK) return null;
		RuleEvaluator[] compiled = new RuleEvaluator[parts.size()];
		for (int i = 0; i < compiled.length; i++) compiled[i] = parts.get(i).compile(context);
		return new Pruned(plan, compiled, context);
	}

	private static final class Pruned implements RuleEvaluator {
		private final Plan plan;
		private final RuleEvaluator[] parts;
		private final MaterialRuleContext context;
		private final int allParts;

		Pruned(Plan plan, RuleEvaluator[] parts, MaterialRuleContext context) {
			this.plan = plan;
			this.parts = parts;
			this.context = context;
			this.allParts = parts.length == 32 ? -1 : (1 << parts.length) - 1;
		}

		@Override
		public @Nullable BlockState tryApply(int blockX, int blockY, int blockZ) {
			int index = blockY - plan.minY;
			if (index < 0 || index >= plan.free.length) return run(allParts, blockX, blockY, blockZ);
			int mask = plan.free[index];
			int belowMask = plan.below[index];
			if (belowMask != mask && blockY < context.getMinSurfaceLevel()) mask = belowMask;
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

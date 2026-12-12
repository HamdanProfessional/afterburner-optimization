package com.afterburner;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class MixinFailures {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("afterburner");
	public static final boolean STRICT = Boolean.getBoolean("afterburner.strictMixins");
	public static final @Nullable String FAIL_EARLY = System.getProperty("afterburner.failMixin");
	public static final @Nullable String FAIL_LATE = System.getProperty("afterburner.failMixinLate");
	public static final @Nullable String FAIL_HOOK = System.getProperty("afterburner.failHook");
	private static final Set<Features> HARD = Set.of(Features.FAST_LIGHT, Features.FAST_MOB_AI, Features.FAST_ORES, Features.FAST_MOB_TICKS, Features.LEAN_SECTIONS, Features.SMOOTH_LIGHT_CACHE, Features.INPUT_AT_PRESS, Features.ALLOC_CUTS);
	private static final Map<Features, Set<Features>> DEPENDENTS = Map.of(
			Features.CHUNK_BATCHING, Set.of(Features.FACE_CULLING, Features.TRANSLUCENT_CULLING, Features.COMPACT_VERTICES, Features.OCCLUSION_CULLING, Features.ENTITY_CULLING, Features.VISIBLE_ANIMATIONS),
			Features.OCCLUSION_CULLING, Set.of(Features.ENTITY_CULLING),
			Features.FAST_COLLISIONS, Set.of(Features.FAST_HOPPERS, Features.HOPPER_CACHE, Features.FAST_ITEM_MERGE));
	private static final Set<Features> FAILED = ConcurrentHashMap.newKeySet();
	private static volatile boolean any;

	private MixinFailures() {
	}

	public static boolean failed(Features feature) {
		return any && FAILED.contains(feature);
	}

	static void hookMissing(String mixin, String target, List<String> hooks) {
		String name = mixin.substring(mixin.lastIndexOf('.') + 1);
		IllegalStateException problem = new IllegalStateException("no place in the game's code for " + hooks);
		Features feature = AfterburnerMixinPlugin.featureOf(name);
		if (STRICT) throw new IllegalStateException("Mixin " + name + " on " + target, problem);
		if (isHard(feature)) {
			explainHard(feature, name, target, problem);
			throw new IllegalStateException("Afterburner: " + feature.key() + " cannot be applied", problem);
		}
		record(feature == null ? Set.of() : Set.of(feature), name, target, problem);
	}

	public static boolean isHard(@Nullable Features feature) {
		return feature != null && HARD.contains(feature);
	}

	static void explainHard(Features feature, String mixin, String target, Throwable cause) {
		LOGGER.error("Afterburner: the optimization \"{}\" cannot be applied: its mixin {} failed on {} ({}). Another mod probably changes the same code. "
				+ "Turn it off with {}=false in config/afterburner.properties (or -Dafterburner.{}=false) and start again.", feature.key(), mixin, target,
				describe(cause), feature.key(), feature.key());
	}

	public static boolean any() {
		return any;
	}

	static void record(Set<Features> features, String mixin, String target, Throwable cause) {
		Set<Features> newly = new java.util.LinkedHashSet<>();
		for (Features f : features) {
			if (DEPENDENTS.containsKey(f)) {
				for (Features d : DEPENDENTS.get(f)) {
					if (FAILED.add(d)) newly.add(d);
				}
			}
			if (FAILED.add(f)) newly.add(f);
		}
		if (!newly.isEmpty()) {
			StringBuilder names = new StringBuilder();
			for (Features f : newly) names.append(names.length() == 0 ? "" : ", ").append(f.key());
			LOGGER.warn("Afterburner: the optimization(s) \"{}\" are switched off for this run: the mixin {} could not be applied to {} ({}). "
					+ "Another mod probably changes the same code. Everything else keeps working.", names, mixin, target, describe(cause));
		} else if (features.isEmpty()) {
			LOGGER.warn("Afterburner: the mixin {} could not be applied to {} ({}) and is skipped.", mixin, target, describe(cause));
		}
		any = true;
	}

	private static String describe(Throwable t) {
		Throwable root = t;
		while (root.getCause() != null && root.getCause() != root) root = root.getCause();
		String message = String.valueOf(root.getMessage());
		return message.length() > 260 ? message.substring(0, 260) + "..." : message;
	}
}

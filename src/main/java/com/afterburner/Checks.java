package com.afterburner;

import java.util.concurrent.atomic.LongAdder;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class Checks {
	private static final Logger LOGGER = LogManager.getLogger("Afterburner");

	public static final Checks RS_COMPARATOR = new Checks("checkRsComparator", "Comparator check", 20_000);
	public static final Checks REDSTONE = new Checks("checkRedstone", "Redstone wire check", 200_000);
	public static final Checks NEAREST = new Checks("checkNearestSort", "Nearest target check", 20_000);
	public static final Checks PUSH = new Checks("checkPush", "Push check", 200_000);
	public static final Checks SPAWN_COUNT = new Checks("checkSpawnCount", "Spawn count check", 2_000);
	public static final Checks STRUCTURES = new Checks("checkStructures", "Structure lookup check", 200_000);
	public static final Checks SECTIONS = new Checks("checkSections", "Section count check", 200_000);
	public static final Checks COLLISION_BLOCKS = new Checks("checkCollisionBlocks", "Collision block check", 2_000_000);
	public static final Checks SECTION_KINDS = new Checks("checkSectionKinds", "Section block kinds check", 500_000);
	public static final Checks BUILD_CACHE = new Checks("checkBuildCache", "Chunk build cache check", 2_000_000);
	public static final Checks LIGHT = new Checks("checkLight", "Light update check", 2_000_000);
	public static final Checks FLUIDS = new Checks("checkFluids", "Fluid spread check", 200_000);
	public static final Checks FLUID_MEMO = new Checks("checkFluidMemo", "Fluid memo check", 1_000_000);
	public static final Checks SHARED_CHUNKS = new Checks("checkSharedChunks", "Shared chunk packet check", 2_000);
	public static final Checks SHARED_PACKING = new Checks("checkSharedBroadcast", "Shared packing check", 2_000);

	private static final Checks[] ALL = {RS_COMPARATOR, REDSTONE, NEAREST, PUSH, SPAWN_COUNT, STRUCTURES, SECTIONS, COLLISION_BLOCKS, SECTION_KINDS, BUILD_CACHE, LIGHT, FLUIDS, FLUID_MEMO, SHARED_CHUNKS, SHARED_PACKING};

	public final boolean on;
	private final String title;
	private final long every;
	private final LongAdder compared = new LongAdder();
	private final LongAdder differed = new LongAdder();

	private Checks(String flag, String title, long every) {
		this.on = Boolean.getBoolean("afterburner." + flag);
		this.title = title;
		this.every = every;
	}

	public void count(boolean same, Object detail) {
		compared.increment();
		if (!same) {
			differed.increment();
			if (differed.sum() <= 5) LOGGER.warn("{}: differs from the game's answer: {}", title, detail);
		}
		if (compared.sum() % every == 0) {
			LOGGER.info("{}: {} compared, {} differed", title, compared.sum(), differed.sum());
		}
	}

	public static String summary() {
		StringBuilder out = new StringBuilder();
		for (Checks check : ALL) {
			if (!check.on) continue;
			if (out.length() > 0) out.append("; ");
			out.append(check.title).append(' ').append(check.compared.sum()).append(" compared, ").append(check.differed.sum()).append(" differed");
		}
		return out.length() == 0 ? "no checks on" : out.toString();
	}
}

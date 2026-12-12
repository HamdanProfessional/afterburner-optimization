package com.afterburner;

import java.util.concurrent.atomic.LongAdder;

public final class DevCounters {
	public static final boolean ON = Boolean.getBoolean("afterburner.dev.count");
	public static final LongAdder LEAF_FACES_LEFT_OUT = new LongAdder();
	public static final LongAdder PARTICLES_SKIPPED = new LongAdder();
	public static final LongAdder PARTICLES_DRAWN = new LongAdder();
	public static final LongAdder BUILDS = new LongAdder();
	public static final LongAdder BUILD_NANOS = new LongAdder();
	public static final LongAdder LIGHT_UPDATES = new LongAdder();
	public static final LongAdder LIGHT_NANOS = new LongAdder();
	public static final LongAdder FLUID_SPREADS = new LongAdder();
	public static final LongAdder FLUID_NANOS = new LongAdder();
	public static final LongAdder FLUID_MEMO_ASKS = new LongAdder();
	public static final LongAdder FLUID_MEMO_HITS = new LongAdder();
	public static final LongAdder CHUNK_PACKETS_BUILT = new LongAdder();
	public static final LongAdder CHUNK_PACKETS_SHARED = new LongAdder();
	public static final LongAdder CHUNK_PACKETS_BLOCK_ENTITIES_DIFFERED = new LongAdder();
	public static final LongAdder PACKED_FIRST = new LongAdder();
	public static final LongAdder PACKED_REUSED = new LongAdder();

	private DevCounters() {
	}

	public static String summary() {
		long builds = BUILDS.sum(), lights = LIGHT_UPDATES.sum(), spreads = FLUID_SPREADS.sum();
		return String.format("leaf faces left out %,d; particles drawn %,d, skipped off screen %,d; chunk builds %,d, %,d us each; light updates %,d, %,d ns each; fluid spreads %,d, %,d ns each; fluid memo %,d of %,d asks kept; chunk packets built %,d, shared %,d (block entities differed in %,d); shared packets packed %,d, reused %,d",
				LEAF_FACES_LEFT_OUT.sum(), PARTICLES_DRAWN.sum(), PARTICLES_SKIPPED.sum(), builds, builds == 0 ? 0 : BUILD_NANOS.sum() / builds / 1000,
				lights, lights == 0 ? 0 : LIGHT_NANOS.sum() / lights, spreads, spreads == 0 ? 0 : FLUID_NANOS.sum() / spreads, FLUID_MEMO_HITS.sum(), FLUID_MEMO_ASKS.sum(),
				CHUNK_PACKETS_BUILT.sum(), CHUNK_PACKETS_SHARED.sum(), CHUNK_PACKETS_BLOCK_ENTITIES_DIFFERED.sum(),
				PACKED_FIRST.sum(), PACKED_REUSED.sum());
	}
}

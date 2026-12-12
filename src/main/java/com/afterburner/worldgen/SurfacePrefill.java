package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.jspecify.annotations.Nullable;

import java.util.BitSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class SurfacePrefill {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.surfacePrefillCheck");
	private static final AtomicLong CHUNKS = new AtomicLong(), ASKED = new AtomicLong(), ALREADY = new AtomicLong(), EMPTY = new AtomicLong(),
			PUT_BACK = new AtomicLong();
	private static final AtomicBoolean WARNED = new AtomicBoolean();
	private static volatile Entry[] cache = new Entry[0];
	private static final int CACHE_SIZE = 8;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-surface-prefill-check"));
	}

	private SurfacePrefill() {
	}

	public static String summary() {
		return "Surface prefill check: " + CHUNKS.get() + " prefilled chunks, " + ASKED.get() + " rule answers at prefilled heights, " + ALREADY.get()
				+ " of them the block already there (not written), " + EMPTY.get() + " with no block (must be 0), " + PUT_BACK.get()
				+ " chunks put back (rule tree changed after the fill)";
	}

	public interface PrefilledChunk {
		@Nullable Plan afterburner$prefill();

		void afterburner$setPrefill(@Nullable Plan plan);
	}

	public static final class Plan {
		final MaterialRule rule;
		final BlockState defaultBlock;
		final int minY;
		final @Nullable BlockState[] blocks;

		Plan(MaterialRule rule, BlockState defaultBlock, int minY, @Nullable BlockState[] blocks) {
			this.rule = rule;
			this.defaultBlock = defaultBlock;
			this.minY = minY;
			this.blocks = blocks;
		}

		public int minY() {
			return minY;
		}

		public @Nullable BlockState[] blocks() {
			return blocks;
		}

		public @Nullable BlockState at(int y) {
			int index = y - minY;
			return index >= 0 && index < blocks.length ? blocks[index] : null;
		}
	}

	private static final class Entry {
		final MaterialRule rule;
		final BlockState defaultBlock;
		final BlockState defaultFluid;
		final int minY;
		final int size;
		final int genMinY;
		final int genDepth;
		final @Nullable Plan plan;

		Entry(MaterialRule rule, BlockState defaultBlock, BlockState defaultFluid, int minY, int size, int genMinY, int genDepth, @Nullable Plan plan) {
			this.rule = rule;
			this.defaultBlock = defaultBlock;
			this.defaultFluid = defaultFluid;
			this.minY = minY;
			this.size = size;
			this.genMinY = genMinY;
			this.genDepth = genDepth;
			this.plan = plan;
		}

		boolean matches(MaterialRule rule, BlockState defaultBlock, BlockState defaultFluid, int minY, int size, int genMinY, int genDepth) {
			return this.rule == rule && this.defaultBlock == defaultBlock && this.defaultFluid == defaultFluid && this.minY == minY
					&& this.size == size && this.genMinY == genMinY && this.genDepth == genDepth;
		}
	}

	public static @Nullable Plan forFill(ChunkAccess chunk, NoiseGeneratorSettings settings, ChunkGenerator generator) {
		if (!(chunk instanceof PrefilledChunk) || !Features.SURFACE_PREFILL.enabled() || MixinFailures.failed(Features.SURFACE_PREFILL)) return null;
		if (!Features.FAST_SURFACE.enabled() || MixinFailures.failed(Features.FAST_SURFACE)) return null;
		if (SharedConstants.DEBUG_DISABLE_SURFACE || SharedConstants.DEBUG_AQUIFERS) return null;
		LevelHeightAccessor heights = chunk.getHeightAccessorForGeneration();
		int minY = heights.getMinY();
		int size = heights.getHeight();
		int genMinY = Math.max(minY, generator.getMinY());
		int genDepth = Math.min(size, generator.getGenDepth());
		MaterialRule rule = settings.materialRule().value();
		BlockState defaultBlock = settings.defaultBlock();
		BlockState defaultFluid = settings.defaultFluid();
		Entry[] entries = cache;
		for (Entry entry : entries) {
			if (entry.matches(rule, defaultBlock, defaultFluid, minY, size, genMinY, genDepth)) return entry.plan;
		}
		Plan plan = make(rule, defaultBlock, defaultFluid, minY, size, new WorldGenerationContext(generator, heights));
		Entry made = new Entry(rule, defaultBlock, defaultFluid, minY, size, genMinY, genDepth, plan);
		Entry[] now = cache;
		int keep = Math.min(now.length, CACHE_SIZE - 1);
		Entry[] next = new Entry[keep + 1];
		System.arraycopy(now, now.length - keep, next, 0, keep);
		next[keep] = made;
		cache = next;
		return plan;
	}

	static @Nullable Plan make(MaterialRule rule, BlockState defaultBlock, BlockState defaultFluid, int minY, int size, WorldGenerationContext generation) {
		if (size <= 0 || !plainSolid(defaultBlock, defaultFluid)) return null;
		try {
			SurfaceReach.Analysis analysis = new SurfaceReach.Analysis(minY, size, generation, null, false);
			BitSet certain = analysis.certain(rule);
			@Nullable BlockState[] blocks = new BlockState[size];
			boolean any = false;
			for (int i = certain.nextSetBit(0); i >= 0 && i < size; i = certain.nextSetBit(i + 1)) {
				BlockState block = analysis.usualBlock(rule, i);
				if (block == null || block == defaultBlock || !behavesAlike(block, defaultBlock, defaultFluid)) continue;
				blocks[i] = block;
				any = true;
			}
			return any ? new Plan(rule, defaultBlock, minY, blocks) : null;
		} catch (RuntimeException notUnderstood) {
			return null;
		}
	}

	private static boolean plainSolid(BlockState block, BlockState fluid) {
		return !block.isAir() && block.getFluidState().isEmpty() && block != fluid && !block.hasBlockEntity();
	}

	static boolean behavesAlike(BlockState block, BlockState defaultBlock, BlockState fluid) {
		if (!plainSolid(block, fluid) || block.isRandomlyTicking() != defaultBlock.isRandomlyTicking()) return false;
		for (Heightmap.Types type : Heightmap.Types.values()) {
			if (type.isOpaque().test(block) != type.isOpaque().test(defaultBlock)) return false;
		}
		return true;
	}

	public static void beforeSurface(ChunkAccess chunk, MaterialRule rule) {
		if (!(chunk instanceof PrefilledChunk prefilled)) return;
		Plan plan = prefilled.afterburner$prefill();
		if (plan == null) return;
		if (CHECK) CHUNKS.incrementAndGet();
		if (plan.rule == rule) return;
		putBack(chunk, plan);
		prefilled.afterburner$setPrefill(null);
		PUT_BACK.incrementAndGet();
		if (WARNED.compareAndSet(false, true)) {
			Afterburner.LOGGER.warn("Surface prefill: the surface of {} was built with another rule tree than the dimension's (another mod changes it); "
					+ "such chunks get vanilla's fill back before their surface", chunk.getPos());
		}
	}

	public static void afterSurface(ChunkAccess chunk) {
		if (chunk instanceof PrefilledChunk prefilled && prefilled.afterburner$prefill() != null) prefilled.afterburner$setPrefill(null);
	}

	public static boolean prefilledAt(Object chunk, int y, @Nullable BlockState state) {
		if (state == null || !(chunk instanceof PrefilledChunk prefilled)) return false;
		Plan plan = prefilled.afterburner$prefill();
		return plan != null && plan.at(y) == state;
	}

	private static void putBack(ChunkAccess chunk, Plan plan) {
		for (int i = 0; i < plan.blocks.length; i++) {
			BlockState block = plan.blocks[i];
			if (block == null) continue;
			int y = plan.minY + i;
			int sectionIndex = chunk.getSectionIndex(y);
			if (sectionIndex < 0 || sectionIndex >= chunk.getSectionsCount()) continue;
			LevelChunkSection section = chunk.getSection(sectionIndex);
			if (section.hasOnlyAir()) continue;
			int localY = y & 15;
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					if (section.getBlockState(x, localY, z) == block) section.setBlockState(x, localY, z, plan.defaultBlock);
				}
			}
		}
	}

	public static void checkAnswer(ChunkAccess chunk, int y, BlockState old, @Nullable BlockState answer) {
		if (!(chunk instanceof PrefilledChunk prefilled)) return;
		Plan plan = prefilled.afterburner$prefill();
		if (plan == null || plan.at(y) == null) return;
		ASKED.incrementAndGet();
		if (answer == old) ALREADY.incrementAndGet();
		if (answer == null && EMPTY.incrementAndGet() <= 10) {
			Afterburner.LOGGER.warn("Surface prefill check: no block from the rule at y {} in {} (there: {}), so the prefill changed a block", y, chunk.getPos(), old);
		}
	}
}

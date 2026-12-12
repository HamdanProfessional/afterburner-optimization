package com.afterburner.tick;

import com.afterburner.Afterburner;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicLong;

public final class TickingSections {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkChunkTicks");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	private static final AtomicLong KEEP_CHECKED = new AtomicLong(), KEEP_DIFFERENT = new AtomicLong();
	private static final AtomicLong FLUID_CHECKED = new AtomicLong(), FLUID_DIFFERENT = new AtomicLong();

	private TickingSections() {
	}

	public interface Owner {
		LevelChunkSection @Nullable [] afterburner$tickingSections();
	}

	public interface Owned {
		void afterburner$own(LevelChunkSection[] ticking, int index, LevelChunkSection quiet);
	}

	public interface Quiet {
		LevelChunkSection afterburner$quietSection();
	}

	public static LevelChunkSection[] pick(LevelChunkSection[] sections, LevelChunk chunk) {
		LevelChunkSection[] ticking = ((Owner) chunk).afterburner$tickingSections();
		if (ticking == null || ticking.length != sections.length) return sections;
		if (CHECK) check(sections, ticking, chunk);
		return ticking;
	}

	private static void check(LevelChunkSection[] sections, LevelChunkSection[] ticking, LevelChunk chunk) {
		CHECKED.incrementAndGet();
		for (int i = 0; i < sections.length; i++) {
			boolean ticks = sections[i].isRandomlyTicking();
			if (ticks ? ticking[i] != sections[i] : ticking[i].isRandomlyTicking()) {
				if (DIFFERENT.incrementAndGet() <= 20) {
					Afterburner.LOGGER.error("Chunk tick check failed: chunk {} section {} ticks {}, array has {}", chunk.getPos(), i, ticks,
							ticking[i] == sections[i] ? "it" : "the quiet one");
				}
				return;
			}
		}
	}

	public static void checkNoTickingFluid(boolean ticks) {
		FLUID_CHECKED.incrementAndGet();
		if (ticks && FLUID_DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Chunk tick check failed: a fluid that random-ticks in a section that counts none");
		}
	}

	public static void checkKeepActive(boolean ours, boolean vanilla) {
		KEEP_CHECKED.incrementAndGet();
		if (ours != vanilla && KEEP_DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Chunk tick check failed: dimension kept active {}, vanilla {}", ours, vanilla);
		}
	}

	public static String summary() {
		return "chunk tick check: " + String.format("%,d", CHECKED.get()) + " chunks compared, " + DIFFERENT.get() + " different; dimension "
				+ String.format("%,d", KEEP_CHECKED.get()) + " compared, " + KEEP_DIFFERENT.get() + " different; fluids "
				+ String.format("%,d", FLUID_CHECKED.get()) + " compared, " + FLUID_DIFFERENT.get() + " different; " + RandomTickMasks.summary();
	}
}

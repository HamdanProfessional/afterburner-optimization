package com.afterburner.tick;

import com.afterburner.Afterburner;
import com.afterburner.mixin.tick.RandValueAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicLong;

public final class RandomTickMasks {
	public static final int BUILDS_PER_TICK = 32;
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong(), MISPLACED = new AtomicLong();

	private RandomTickMasks() {
	}

	public interface Masked {
		long @Nullable [] afterburner$tickMask();

		void afterburner$setTickMask(long @Nullable [] mask);
	}

	public static int index(int x, int y, int z) {
		return y << 8 | z << 4 | x;
	}

	public static boolean ticks(BlockState state) {
		return state.isRandomlyTicking() || state.getFluidState().isRandomlyTicking();
	}

	public static long[] build(LevelChunkSection section) {
		long[] mask = new long[64];
		for (int index = 0; index < 4096; index++) {
			if (ticks(section.getBlockState(index & 15, index >> 8, index >> 4 & 15))) mask[index >>> 6] |= 1L << index;
		}
		return mask;
	}

	public static void set(long[] mask, int index, boolean ticks) {
		if (ticks) mask[index >>> 6] |= 1L << index;
		else mask[index >>> 6] &= ~(1L << index);
	}

	public static void tick(ServerLevel level, LevelChunk chunk, LevelChunkSection section, int sectionIndex, int tickSpeed, long[] mask) {
		ChunkPos chunkPos = chunk.getPos();
		int minX = chunkPos.getMinBlockX();
		int minZ = chunkPos.getMinBlockZ();
		int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(sectionIndex));
		RandValueAccessor positions = (RandValueAccessor) level;
		ProfilerFiller profiler = Profiler.get();
		for (int i = 0; i < tickSpeed; i++) {
			int value = positions.afterburner$randValue() * 3 + 1013904223;
			positions.afterburner$setRandValue(value);
			int bits = value >> 2;
			int x = bits & 15, y = bits >> 16 & 15, z = bits >> 8 & 15;
			int index = index(x, y, z);
			if ((mask[index >>> 6] & 1L << index) == 0) {
				if (TickingSections.CHECK) checkPassed(section, x, y, z);
				continue;
			}
			BlockPos pos = new BlockPos(minX + x, minY + y, minZ + z);
			profiler.push("randomTick");
			BlockState state = section.getBlockState(x, y, z);
			if (state.isRandomlyTicking()) {
				state.randomTick(level, pos, level.getRandom());
			}
			FluidState fluid = state.getFluidState();
			if (fluid.isRandomlyTicking()) {
				fluid.randomTick(level, pos, level.getRandom());
			}
			profiler.pop();
		}
	}

	private static void checkPassed(LevelChunkSection section, int x, int y, int z) {
		CHECKED.incrementAndGet();
		BlockState state = section.getBlockState(x, y, z);
		if (ticks(state) && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Chunk tick check failed: {} at {} {} {} in a section random-ticks but its bit isn't set", state, x, y, z);
		}
	}

	public static void misplaced() {
		if (MISPLACED.incrementAndGet() == 1) {
			Afterburner.LOGGER.warn("Faster chunk ticks: the random tick loop isn't as expected, so its sections tick the vanilla way");
		}
	}

	public static String summary() {
		return "random tick bits " + String.format("%,d", CHECKED.get()) + " spots passed by checked, " + DIFFERENT.get() + " different"
				+ (MISPLACED.get() > 0 ? ", loop not as expected " + MISPLACED.get() + " times" : "");
	}
}

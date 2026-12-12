package com.afterburner.ai;

import com.afterburner.mixin.ai.PathRegionAccessor;
import com.afterburner.mixin.ai.WalkNodeEvaluatorInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import org.jspecify.annotations.Nullable;

public final class PathDanger {
	public interface State {
		int afterburner$pathDanger();

		void afterburner$setPathDanger(int value);
	}

	public interface Section {
		boolean afterburner$pathDanger();
	}

	private static volatile int epoch = 1;

	private PathDanger() {
	}

	public static int epoch() {
		return epoch;
	}

	public static synchronized void tagsChanged() {
		epoch++;
	}

	public static boolean dangerous(BlockState state) {
		State s = (State) state;
		int e = epoch;
		int value = s.afterburner$pathDanger();
		if (value >>> 1 == e) return (value & 1) != 0;
		boolean danger = workOut(state);
		s.afterburner$setPathDanger(e << 1 | (danger ? 1 : 0));
		return danger;
	}

	private static boolean workOut(BlockState state) {
		if (!state.getFluidState().isEmpty() || FabricPathTypes.hasOwn(state.getBlock())) return true;
		try {
			PathType type = WalkNodeEvaluatorInvoker.afterburner$pathTypeFromState(new OneBlock(state), BlockPos.ZERO);
			return type == PathType.DAMAGING || type == PathType.FIRE || type == PathType.LAVA || type == PathType.WATER
					|| type == PathType.DAMAGE_CAUTIOUS;
		} catch (RuntimeException e) {
			return true;
		}
	}

	public static boolean mayBeNear(PathfindingContext context, int x, int y, int z) {
		if (!FabricPathTypes.KNOWN) return true;
		CollisionGetter level = context.level();
		int minSectionY = (y - 1) >> 4, maxSectionY = (y + 1) >> 4;
		for (int cx = (x - 1) >> 4; cx <= (x + 1) >> 4; cx++) {
			for (int cz = (z - 1) >> 4; cz <= (z + 1) >> 4; cz++) {
				ChunkAccess chunk;
				if (level instanceof PathRegionAccessor region) {
					ChunkAccess[][] chunks = region.afterburner$chunks();
					int xc = cx - region.afterburner$centerX(), zc = cz - region.afterburner$centerZ();
					if (xc < 0 || xc >= chunks.length || zc < 0 || zc >= chunks[xc].length) continue;
					chunk = chunks[xc][zc];
					if (chunk == null) continue;
				} else if (level instanceof ServerLevel serverLevel) {
					chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
					if (chunk == null) return true;
				} else {
					return true;
				}
				if (sectionsMayHave(chunk, minSectionY, maxSectionY)) return true;
			}
		}
		return false;
	}

	private static boolean sectionsMayHave(ChunkAccess chunk, int minSectionY, int maxSectionY) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int sy = minSectionY; sy <= maxSectionY; sy++) {
			int index = chunk.getSectionIndexFromSectionY(sy);
			if (index < 0 || index >= sections.length) continue;
			LevelChunkSection section = sections[index];
			if (section != null && ((Section) section).afterburner$pathDanger()) return true;
		}
		return false;
	}

	private record OneBlock(BlockState state) implements BlockGetter {
		@Override
		public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return state;
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return state.getFluidState();
		}

		@Override
		public int getHeight() {
			return 384;
		}

		@Override
		public int getMinY() {
			return -64;
		}
	}
}

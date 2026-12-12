package com.afterburner.redstone;

import com.afterburner.Afterburner;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

public final class EdgeSignals {
	private static final int MAX_WAITING = 4096;
	private static final Map<ServerLevel, Set<Waiting>> WAITING = new IdentityHashMap<>();
	private static long deferred, ran;

	private EdgeSignals() {
	}

	private record Waiting(BlockPos pos, Block block) {
	}

	public static boolean deferIfWaiting(ServerLevel level, BlockPos pos, Block block) {
		if (!wouldWait(level, pos)) return false;
		Set<Waiting> set = WAITING.computeIfAbsent(level, l -> new LinkedHashSet<>());
		if (set.size() >= MAX_WAITING) return false;
		if (set.add(new Waiting(pos.immutable(), block)) && deferred++ == 0) {
			Afterburner.LOGGER.info("[Afterburner] A comparator update next to a chunk still being made waits for it instead of freezing the server");
		}
		return true;
	}

	public static void tick(ServerLevel level) {
		Set<Waiting> set = WAITING.get(level);
		if (set == null || set.isEmpty()) return;
		Iterator<Waiting> it = set.iterator();
		Waiting[] ready = new Waiting[set.size()];
		int n = 0;
		while (it.hasNext()) {
			Waiting w = it.next();
			if (!wouldWait(level, w.pos())) {
				ready[n++] = w;
				it.remove();
			}
		}
		for (int i = 0; i < n; i++) {
			level.updateNeighbourForOutputSignal(ready[i].pos(), ready[i].block());
			ran++;
		}
	}

	public static void forget(ServerLevel level) {
		WAITING.remove(level);
	}

	private static boolean wouldWait(ServerLevel level, BlockPos pos) {
		ServerChunkCache chunks = level.getChunkSource();
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos next = pos.relative(direction);
			int cx = next.getX() >> 4, cz = next.getZ() >> 4;
			if (!chunks.hasChunk(cx, cz)) continue;
			LevelChunk chunk = chunks.getChunkNow(cx, cz);
			if (chunk == null) return true;
			BlockState state = chunk.getBlockState(next);
			if (!state.isRedstoneConductor(level, next)) continue;
			BlockPos beyond = next.relative(direction);
			int bx = beyond.getX() >> 4, bz = beyond.getZ() >> 4;
			if ((bx != cx || bz != cz) && chunks.hasChunk(bx, bz) && chunks.getChunkNow(bx, bz) == null) return true;
		}
		return false;
	}

	public static String counts() {
		return deferred + " kept, " + ran + " run later";
	}
}

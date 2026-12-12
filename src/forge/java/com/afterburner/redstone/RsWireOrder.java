package com.afterburner.redstone;

import com.afterburner.Afterburner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public final class RsWireOrder {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkRsWireOrder");
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	private RsWireOrder() {
	}

	public static void updateNeighbors(Level level, BlockPos pos, Block wireBlock) {
		BlockPos[] positions = new BlockPos[7];
		positions[0] = pos;
		for (int i = 0; i < 6; i++) {
			positions[i + 1] = pos.relative(DIRECTIONS[i]);
		}
		BlockPos[] ordered = order(positions);
		if (CHECK) check(positions, ordered);
		for (BlockPos blockPos : ordered) {
			level.updateNeighborsAt(blockPos, wireBlock);
		}
	}

	static BlockPos[] order(BlockPos[] positions) {
		int n = positions.length;
		int[] buckets = new int[n];
		BlockPos[] out = new BlockPos[n];
		int count = 0;
		for (int i = 0; i < n; i++) {
			BlockPos p = positions[i];
			int h = (p.getY() + p.getZ() * 31) * 31 + p.getX();
			int bucket = (h ^ h >>> 16) & 15;
			int at = count;
			while (at > 0 && buckets[at - 1] > bucket) {
				buckets[at] = buckets[at - 1];
				out[at] = out[at - 1];
				at--;
			}
			buckets[at] = bucket;
			out[at] = p;
			count++;
		}
		return out;
	}

	private static void check(BlockPos[] added, BlockPos[] ordered) {
		Set<BlockPos> set = new HashSet<>();
		for (BlockPos p : added) set.add(p);
		int i = 0;
		boolean same = set.size() == ordered.length;
		for (BlockPos p : set) {
			if (i >= ordered.length || !ordered[i++].equals(p)) same = false;
		}
		long n = CHECKED.incrementAndGet();
		if (!same && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Wire update order differs at {}", added[0]);
		}
		if (n % 100000 == 0) Afterburner.LOGGER.info(summary());
	}

	public static String summary() {
		return "Wire update order check: " + String.format("%,d", CHECKED.get()) + " compared, " + WRONG.get() + " different";
	}
}

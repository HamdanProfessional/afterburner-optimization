package com.afterburner.tick;

import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

public final class FluidSpread {
	public static final class Memo {
		private final BlockPos origin;
		private final Int2IntOpenHashMap slopes = new Int2IntOpenHashMap();
		private final Int2ByteOpenHashMap passes = new Int2ByteOpenHashMap();

		private Memo(BlockPos origin) {
			this.origin = origin;
			slopes.defaultReturnValue(Integer.MIN_VALUE);
			passes.defaultReturnValue((byte) -1);
		}

		private int key(BlockPos pos, Direction direction, int extra, int extraBits) {
			int dx = pos.getX() - origin.getX();
			int dz = pos.getZ() - origin.getZ();
			int side = direction.get2DDataValue();
			if (pos.getY() != origin.getY() || side < 0 || dx < -127 || dx > 127 || dz < -127 || dz > 127) return -1;
			return ((((dx + 128) << 8 | dz + 128) << extraBits | extra) << 2) | side;
		}

		public int slopeKey(BlockPos pos, int pass, Direction from) {
			return pass < 0 || pass >= 64 ? -1 : key(pos, from, pass, 6);
		}

		public int slope(int key) {
			return slopes.get(key);
		}

		public void slope(int key, int distance) {
			slopes.put(key, distance);
		}

		public int passKey(BlockPos pos, Direction direction) {
			return key(pos, direction, 0, 0);
		}

		public byte pass(int key) {
			return passes.get(key);
		}

		public void pass(int key, boolean passes) {
			this.passes.put(key, (byte) (passes ? 1 : 0));
		}
	}

	private static final ThreadLocal<@Nullable Memo> CURRENT = new ThreadLocal<>();

	private FluidSpread() {
	}

	public static @Nullable Memo start(BlockPos origin) {
		Memo outer = CURRENT.get();
		CURRENT.set(new Memo(origin));
		return outer;
	}

	public static void end(@Nullable Memo outer) {
		CURRENT.set(outer);
	}

	public static @Nullable Memo current() {
		return CURRENT.get();
	}
}

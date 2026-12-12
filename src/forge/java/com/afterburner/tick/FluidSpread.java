package com.afterburner.tick;

import com.afterburner.Afterburner;
import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

public final class FluidSpread {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkFluids");
	private static final AtomicLong COMPARED = new AtomicLong(), DIFFERENT = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("[afterburner] " + summary()), "afterburner-fluidcheck"));
	}

	public static void compared(Object remembered, Object read, BlockPos pos) {
		long n = COMPARED.incrementAndGet();
		if (remembered != read && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Fluid spread: block at {} changed during a spread: remembered {}, now {}", pos, remembered, read);
		}
		if (n == 1 || n % 1_000_000 == 0) Afterburner.LOGGER.info(summary());
	}

	public static String summary() {
		return "fluid spread check: " + String.format("%,d", COMPARED.get()) + " remembered blocks compared, " + DIFFERENT.get() + " different";
	}

	public static final class Memo {
		private final Object level;
		private final BlockPos origin;
		private @Nullable Int2IntOpenHashMap slopes;
		private @Nullable Int2ByteOpenHashMap passes;
		private @Nullable BlockState @Nullable [] states;

		private Memo(Object level, BlockPos origin) {
			this.level = level;
			this.origin = origin;
		}

		public int stateIndex(Object level, BlockPos pos) {
			int dx = pos.getX() - origin.getX() + 2, dy = pos.getY() - origin.getY() + 1, dz = pos.getZ() - origin.getZ() + 2;
			if (level != this.level || dx < 0 || dx > 4 || dy < 0 || dy > 2 || dz < 0 || dz > 4) return -1;
			return (dy * 5 + dz) * 5 + dx;
		}

		public @Nullable BlockState state(int index) {
			BlockState[] states = this.states;
			return states == null ? null : states[index];
		}

		public void state(int index, BlockState state) {
			BlockState[] states = this.states;
			if (states == null) this.states = states = new BlockState[75];
			states[index] = state;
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
			Int2IntOpenHashMap slopes = this.slopes;
			return slopes == null ? Integer.MIN_VALUE : slopes.get(key);
		}

		public void slope(int key, int distance) {
			Int2IntOpenHashMap slopes = this.slopes;
			if (slopes == null) {
				this.slopes = slopes = new Int2IntOpenHashMap();
				slopes.defaultReturnValue(Integer.MIN_VALUE);
			}
			slopes.put(key, distance);
		}

		public int passKey(BlockPos pos, Direction direction) {
			return key(pos, direction, 0, 0);
		}

		public byte pass(int key) {
			Int2ByteOpenHashMap passes = this.passes;
			return passes == null ? -1 : passes.get(key);
		}

		public void pass(int key, boolean passes) {
			Int2ByteOpenHashMap map = this.passes;
			if (map == null) {
				this.passes = map = new Int2ByteOpenHashMap();
				map.defaultReturnValue((byte) -1);
			}
			map.put(key, (byte) (passes ? 1 : 0));
		}
	}

	private static final ThreadLocal<@Nullable Memo> CURRENT = new ThreadLocal<>();
	private static volatile @Nullable Thread owner;
	private static @Nullable Memo ownerMemo;

	private FluidSpread() {
	}

	public static @Nullable Memo start(Object level, BlockPos origin) {
		Memo memo = new Memo(level, origin);
		Thread thread = Thread.currentThread();
		Thread o = owner;
		if (o != thread && (o == null || !o.isAlive())) {
			synchronized (FluidSpread.class) {
				o = owner;
				if (o == null || !o.isAlive()) {
					ownerMemo = null;
					owner = o = thread;
				}
			}
		}
		if (o == thread) {
			Memo outer = ownerMemo;
			ownerMemo = memo;
			return outer;
		}
		Memo outer = CURRENT.get();
		CURRENT.set(memo);
		return outer;
	}

	public static void end(@Nullable Memo outer) {
		if (Thread.currentThread() == owner) ownerMemo = outer;
		else CURRENT.set(outer);
	}

	public static @Nullable Memo current() {
		return Thread.currentThread() == owner ? ownerMemo : CURRENT.get();
	}

	public static boolean onOwnerThread() {
		return Thread.currentThread() == owner;
	}
}

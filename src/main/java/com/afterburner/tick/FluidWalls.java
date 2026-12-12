package com.afterburner.tick;

import com.afterburner.Afterburner;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.atomic.AtomicLong;

public final class FluidWalls {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkFluidWalls");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("[afterburner] " + summary()), "Afterburner fluid wall check"));
	}

	private static final int BITS = 12;
	private static final int SIZE = 1 << BITS;
	private static final Direction[] DIRECTIONS = Direction.values();

	public static final class Table {
		private final BlockState[] sources = new BlockState[SIZE];
		private final BlockState[] targets = new BlockState[SIZE];
		private final byte[] answers = new byte[SIZE];
		private int spot;

		private Table() {
		}

		public int find(BlockState source, BlockState target, Direction direction) {
			int hash = (System.identityHashCode(source) * 31 + System.identityHashCode(target)) * 0x9E3779B1 + direction.ordinal();
			int at = (hash ^ hash >>> 15) * 0x85EBCA6B >>> 32 - BITS;
			spot = at;
			byte answer = answers[at];
			if (answer != 0 && sources[at] == source && targets[at] == target && (answer >> 1) - 1 == direction.ordinal()) return answer & 1;
			return -1;
		}

		public void remember(BlockState source, BlockState target, Direction direction, boolean passes) {
			int at = spot;
			sources[at] = source;
			targets[at] = target;
			answers[at] = (byte) (direction.ordinal() + 1 << 1 | (passes ? 1 : 0));
		}
	}

	private static final ThreadLocal<Table> TABLES = ThreadLocal.withInitial(Table::new);

	private FluidWalls() {
	}

	private static final Table OWNER_TABLE = new Table();

	public static Table table() {
		return FluidSpread.onOwnerThread() ? OWNER_TABLE : TABLES.get();
	}

	public static void check(boolean remembered, boolean worked) {
		long n = CHECKED.incrementAndGet();
		if (remembered != worked && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Fluid wall check failed: remembered {} but vanilla works out {}", remembered, worked);
		}
		if (n == 1 || n % 1_000_000 == 0) Afterburner.LOGGER.info(summary());
	}

	public static String summary() {
		return "fluid wall check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different";
	}
}

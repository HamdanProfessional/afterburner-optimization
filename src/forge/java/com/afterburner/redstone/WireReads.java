package com.afterburner.redstone;

import com.afterburner.Afterburner;
import com.afterburner.mixin.redstone.RedstoneWireAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class WireReads {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkRedstone");
	private static final boolean MEMO = com.afterburner.Features.WIRE_MEMO.enabled();
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	public static final boolean COUNT = Boolean.getBoolean("afterburner.rsCountWires");
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();

	private final BlockState[] states = new BlockState[125];
	private final BlockPos[] positions = new BlockPos[125];
	private final int[] stamps = new int[125];
	private final byte[] conductors = new byte[125];
	private int stamp;
	private boolean tainted;
	private int readMask;
	private Level level;
	private BlockPos origin;

	public boolean busy() {
		return this.level != null;
	}

	public boolean tainted() {
		return this.tainted;
	}

	public int readMask() {
		return this.readMask;
	}

	public int targetStrength(Level level, BlockPos pos, RedStoneWireBlock wire) {
		this.level = level;
		this.origin = pos;
		this.tainted = false;
		this.readMask = 0;
		if (++this.stamp == 0) {
			Arrays.fill(this.stamps, 0);
			this.stamp = 1;
		}
		try {
			RedstoneWireAccessor signals = (RedstoneWireAccessor) wire;
			signals.afterburner$setShouldSignal(false);
			int blockSignal = this.bestNeighborSignal();
			signals.afterburner$setShouldSignal(true);
			int strength = blockSignal == 15 ? blockSignal : Math.max(blockSignal, this.incomingWireSignal(wire));
			if (COUNT) this.count(strength);
			return strength;
		} finally {
			this.level = null;
		}
	}

	private void count(int strength) {
		long h = 1469598103934665603L;
		boolean entities = false;
		int reads = 0;
		for (int i = 0; i < 125; i++) {
			if (this.stamps[i] != this.stamp) continue;
			reads++;
			BlockState s = this.states[i];
			h = (h ^ (i * 1000003L + net.minecraft.world.level.block.Block.getId(s))) * 1099511628211L;
			if (s.hasBlockEntity()) entities = true;
		}
		RsWireCount.record(this.origin.asLong(), h, RsWireMemo.sectionSignature(this.level, this.origin), strength, reads, entities);
	}

	private int bestNeighborSignal() {
		int best = 0;
		for (Direction direction : DIRECTIONS) {
			int signal = this.signal(direction.getStepX(), direction.getStepY(), direction.getStepZ(), direction);
			if (signal >= 15) {
				return 15;
			}
			if (signal > best) {
				best = signal;
			}
		}
		return best;
	}

	private int signal(int dx, int dy, int dz, Direction direction) {
		int signal = this.state(dx, dy, dz).getSignal(this.level, this.pos(dx, dy, dz), direction);
		return this.conductor(dx, dy, dz) ? Math.max(signal, this.directSignalTo(dx, dy, dz)) : signal;
	}

	private int directSignalTo(int dx, int dy, int dz) {
		int result = 0;
		for (Direction direction : DIRECTIONS) {
			int ax = dx + direction.getStepX(), ay = dy + direction.getStepY(), az = dz + direction.getStepZ();
			result = Math.max(result, this.state(ax, ay, az).getDirectSignal(this.level, this.pos(ax, ay, az), direction));
			if (result >= 15) {
				return result;
			}
		}
		return result;
	}

	private int incomingWireSignal(RedStoneWireBlock wire) {
		int wireSignal = 0;
		for (Direction direction : HORIZONTAL) {
			int dx = direction.getStepX(), dz = direction.getStepZ();
			wireSignal = Math.max(wireSignal, wireSignal(wire, this.state(dx, 0, dz)));
			if (this.conductor(dx, 0, dz) && !this.conductor(0, 1, 0)) {
				wireSignal = Math.max(wireSignal, wireSignal(wire, this.state(dx, 1, dz)));
			} else if (!this.conductor(dx, 0, dz)) {
				wireSignal = Math.max(wireSignal, wireSignal(wire, this.state(dx, -1, dz)));
			}
		}
		return Math.max(0, wireSignal - 1);
	}

	private static int wireSignal(RedStoneWireBlock wire, BlockState state) {
		return state.is(wire) ? state.getValue(RedStoneWireBlock.POWER) : 0;
	}

	private int index(int dx, int dy, int dz) {
		int i = (dx + 2) * 25 + (dy + 2) * 5 + dz + 2;
		if (this.stamps[i] != this.stamp) {
			this.stamps[i] = this.stamp;
			if (MEMO) this.readMask |= RsWireMemo.BIT[i];
			BlockPos pos = this.origin.offset(dx, dy, dz);
			this.positions[i] = pos;
			BlockState state = this.level.getBlockState(pos);
			this.states[i] = state;
			this.conductors[i] = 0;
			if (MEMO && !this.tainted && RsWireMemo.taints(state)) this.tainted = true;
		}
		return i;
	}

	private BlockState state(int dx, int dy, int dz) {
		return this.states[this.index(dx, dy, dz)];
	}

	private BlockPos pos(int dx, int dy, int dz) {
		return this.positions[this.index(dx, dy, dz)];
	}

	private boolean conductor(int dx, int dy, int dz) {
		int i = this.index(dx, dy, dz);
		if (this.conductors[i] == 0) this.conductors[i] = (byte) (this.states[i].isRedstoneConductor(this.level, this.positions[i]) ? 2 : 1);
		return this.conductors[i] == 2;
	}

	public static void checked(BlockPos pos, String what, int ours, int vanilla) {
		CHECKED.incrementAndGet();
		if (ours != vanilla && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Redstone check failed at {}: {} {}, vanilla {}", pos, what, ours, vanilla);
		}
	}

	public static String summary() {
		return "Redstone check: " + String.format("%,d", CHECKED.get()) + " compared, " + WRONG.get() + " different";
	}
}

package com.afterburner.collision;

import com.afterburner.Afterburner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

public final class ScCollide {
	public static final boolean CHECK = CollisionCheck.ENABLED;
	private static final AtomicLong CALLS = new AtomicLong();
	private static final AtomicLong CELLS = new AtomicLong();
	private static final AtomicLong OTHERS = new AtomicLong();
	private static final AtomicLong BUSY = new AtomicLong();
	private static final AtomicLong SUPPORT = new AtomicLong();
	private static final BiFunction<BlockPos.MutableBlockPos, VoxelShape, VoxelShape> SHAPE = (p, shape) -> shape;
	private static final BiFunction<BlockPos.MutableBlockPos, VoxelShape, BlockPos> POS = (p, shape) -> p;
	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-box-collide-check"));
	}

	private ScCollide() {
	}

	private static final class Scratch {
		boolean busy;
		int n;
		ScCellData[] cells = new ScCellData[64];
		double[] offsets = new double[64 * 3];
		VoxelShape[] shapes = new VoxelShape[64];

		void grow() {
			int size = cells.length * 2;
			cells = java.util.Arrays.copyOf(cells, size);
			shapes = java.util.Arrays.copyOf(shapes, size);
			offsets = java.util.Arrays.copyOf(offsets, size * 3);
		}

		void addShape(VoxelShape shape) {
			if (n == cells.length) grow();
			cells[n] = null;
			shapes[n++] = shape;
		}

		void addCell(ScCellData cell, int x, int y, int z) {
			if (n == cells.length) grow();
			cells[n] = cell;
			shapes[n] = null;
			int o = n++ * 3;
			offsets[o] = x;
			offsets[o + 1] = y;
			offsets[o + 2] = z;
		}

		void clear() {
			java.util.Arrays.fill(shapes, 0, n, null);
			java.util.Arrays.fill(cells, 0, n, null);
			if (cells.length > 4096) {
				cells = new ScCellData[64];
				shapes = new VoxelShape[64];
				offsets = new double[64 * 3];
			}
			n = 0;
		}
	}

	public static @Nullable Vec3 collide(@Nullable Entity source, Vec3 movement, AABB box, Level level, List<VoxelShape> entityColliders) {
		Scratch s = SCRATCH.get();
		if (s.busy) {
			BUSY.incrementAndGet();
			return null;
		}
		s.busy = true;
		try {
			AABB search = box.expandTowards(movement);
			for (int i = 0, size = entityColliders.size(); i < size; i++) s.addShape(entityColliders.get(i));
			if (source != null) {
				WorldBorder border = level.getWorldBorder();
				if (border.isInsideCloseToBorder(source, search)) s.addShape(border.getCollisionShape());
			}
			CollisionContext context = source == null ? CollisionContext.empty() : CollisionContext.of(source);
			Object walk = new BlockCollisions<>(level, context, search, false, SHAPE);
			if (!(walk instanceof ScBlockScan scan)) return null;
			int cells = 0, others = 0;
			VoxelShape raw;
			while ((raw = scan.afterburner$nextRaw()) != null) {
				BlockPos.MutableBlockPos pos = scan.afterburner$scanPos();
				ScCellData cell = ((ScCell) raw).afterburner$cellData();
				if (cell != null) {
					s.addCell(cell, pos.getX(), pos.getY(), pos.getZ());
					cells++;
				} else {
					VoxelShape moved = scan.afterburner$movedShape();
					s.addShape(moved != null ? moved : raw.move(pos));
					others++;
				}
			}
			CALLS.incrementAndGet();
			CELLS.addAndGet(cells);
			OTHERS.addAndGet(others);
			if (s.n == 0) return movement;
			Vec3 resolved = Vec3.ZERO;
			for (Direction.Axis axis : Direction.axisStepOrder(movement)) {
				double axisMovement = movement.get(axis);
				if (axisMovement != 0.0) {
					double clipped = clip(s, axis, box.move(resolved), axisMovement);
					resolved = resolved.with(axis, clipped);
				}
			}
			return resolved;
		} finally {
			s.clear();
			s.busy = false;
		}
	}

	private static double clip(Scratch s, Direction.Axis axis, AABB moving, double distance) {
		int ia = axis.ordinal();
		int ib = ia == 2 ? 0 : ia + 1, ic = ib == 2 ? 0 : ib + 1;
		ScCellData[] cells = s.cells;
		for (int i = 0, n = s.n; i < n; i++) {
			if (Math.abs(distance) < 1.0E-7) return 0.0;
			ScCellData cell = cells[i];
			if (cell != null) {
				int o = i * 3;
				distance = clipCell(cell, ia, ib, ic, moving, s.offsets[o + ia], s.offsets[o + ib], s.offsets[o + ic], distance);
			} else {
				distance = s.shapes[i].collide(axis, moving, distance);
			}
		}
		return distance;
	}

	private static double min(AABB box, int axis) {
		return axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ;
	}

	private static double max(AABB box, int axis) {
		return axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ;
	}

	private static int find(double[] coords, int n, double offset, double value) {
		int i = 0;
		while (i <= n && !(value < coords[i] + offset)) i++;
		return i - 1;
	}

	static double clipCell(ScCellData shape, int ia, int ib, int ic, AABB moving, double oa, double ob, double oc, double distance) {
		int na = shape.size[ia], nb = shape.size[ib], nc = shape.size[ic];
		double[] ca = shape.coords[ia], cb = shape.coords[ib], cc = shape.coords[ic];
		double minA = min(moving, ia), maxA = max(moving, ia);
		int bMin = Math.max(0, find(cb, nb, ob, min(moving, ib) + 1.0E-7));
		int bMax = Math.min(nb, find(cb, nb, ob, max(moving, ib) - 1.0E-7) + 1);
		if (Math.max(bMin, shape.from[ib]) >= Math.min(bMax, shape.to[ib])) return distance;
		int cMin = Math.max(0, find(cc, nc, oc, min(moving, ic) + 1.0E-7));
		int cMax = Math.min(nc, find(cc, nc, oc, max(moving, ic) - 1.0E-7) + 1);
		if (Math.max(cMin, shape.from[ic]) >= Math.min(cMax, shape.to[ic])) return distance;
		if (distance > 0.0) {
			int aMax = find(ca, na, oa, maxA - 1.0E-7);
			int a = Math.max(aMax + 1, shape.from[ia]);
			if (a < shape.to[ia]) {
				double newDistance = (ca[a] + oa) - maxA;
				if (newDistance >= -1.0E-7) distance = Math.min(distance, newDistance);
			}
		} else if (distance < 0.0) {
			int aMin = find(ca, na, oa, minA + 1.0E-7);
			int a = Math.min(aMin - 1, shape.to[ia] - 1);
			if (a >= shape.from[ia]) {
				double newDistance = (ca[a + 1] + oa) - minA;
				if (newDistance <= 1.0E-7) distance = Math.max(distance, newDistance);
			}
		}
		return distance;
	}

	public static @Nullable Optional<BlockPos> findSupportingBlock(Level level, Entity source, AABB box) {
		Object walk = new BlockCollisions<>(level, source, box, false, POS);
		if (!(walk instanceof ScBlockScan scan)) return null;
		SUPPORT.incrementAndGet();
		BlockPos mainSupport = null;
		double mainSupportDistance = Double.MAX_VALUE;
		while (scan.afterburner$nextRaw() != null) {
			BlockPos pos = scan.afterburner$scanPos();
			double distance = pos.distToCenterSqr(source.position());
			if (distance < mainSupportDistance || distance == mainSupportDistance && (mainSupport == null || mainSupport.compareTo(pos) < 0)) {
				mainSupport = pos.immutable();
				mainSupportDistance = distance;
			}
		}
		return Optional.ofNullable(mainSupport);
	}

	public static void compare(Vec3 mine, Vec3 vanilla, Vec3 movement, AABB box, @Nullable Entity source) {
		boolean same = Double.doubleToRawLongBits(mine.x) == Double.doubleToRawLongBits(vanilla.x)
				&& Double.doubleToRawLongBits(mine.y) == Double.doubleToRawLongBits(vanilla.y)
				&& Double.doubleToRawLongBits(mine.z) == Double.doubleToRawLongBits(vanilla.z);
		CollisionCheck.result("box collide", same, same ? "" : "movement " + movement + " box " + box + " by " + source + ": vanilla " + vanilla + ", got " + mine);
	}

	public static void compareSupport(Optional<BlockPos> mine, Optional<BlockPos> vanilla, AABB box, Entity source) {
		CollisionCheck.result("supporting block", mine.equals(vanilla), mine.equals(vanilla) ? "" : "box " + box + " by " + source + ": vanilla " + vanilla + ", got " + mine);
	}

	public static String summary() {
		long calls = CALLS.get(), cells = CELLS.get(), others = OTHERS.get();
		return String.format("box collide: %,d collides, %,d one-box shapes and %,d other shapes (%.1f%% fell back to vanilla's clip), %,d asked while busy, %,d supporting-block lookups; ",
				calls, cells, others, 100.0 * others / Math.max(1, cells + others), BUSY.get(), SUPPORT.get()) + CollisionCheck.summary();
	}
}

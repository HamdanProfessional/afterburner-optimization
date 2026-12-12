package com.afterburner.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.mixin.memory.BitSetShapeAccessor;
import com.afterburner.mixin.memory.VoxelShapeAccessor;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;

public final class SharedShapes {
	private static final Map<Key, VoxelShape> SHAPES = new HashMap<>();
	private static int made, shared;

	private SharedShapes() {
	}

	public static synchronized VoxelShape share(VoxelShape shape) {
		if (!shareable(shape)) return shape;
		made++;
		VoxelShape kept = SHAPES.putIfAbsent(new Key(shape), shape);
		if (kept == null) return shape;
		shared++;
		return kept;
	}

	public static synchronized VoxelShape same(VoxelShape shape) {
		if (!Features.SHARED_SHAPES.enabled() || MixinFailures.failed(Features.SHARED_SHAPES) || !shareable(shape)) return shape;
		VoxelShape kept = SHAPES.putIfAbsent(new Key(shape), shape);
		return kept == null ? shape : kept;
	}

	private static boolean shareable(VoxelShape shape) {
		if (shape == Shapes.block() || shape == Shapes.empty()) return false;
		Class<?> type = shape.getClass();
		if (type != ArrayVoxelShape.class && type != CubeVoxelShape.class) return false;
		return ((VoxelShapeAccessor) shape).afterburner$cells().getClass() == BitSetDiscreteVoxelShape.class;
	}

	public static synchronized String summary() {
		return "Block shapes: " + String.format("%,d", shared) + " of " + String.format("%,d", made) + " shared";
	}

	private static final class Key {
		private static final Direction.Axis[] AXES = Direction.Axis.values();
		private final VoxelShape shape;
		private final int hash;

		Key(VoxelShape shape) {
			this.shape = shape;
			DiscreteVoxelShape cells = ((VoxelShapeAccessor) shape).afterburner$cells();
			int h = shape.getClass().getName().hashCode();
			for (Direction.Axis axis : AXES) {
				h = 31 * h + cells.getSize(axis);
				h = 31 * h + shape.getCoords(axis).hashCode();
			}
			this.hash = 31 * h + ((BitSetShapeAccessor) cells).afterburner$storage().hashCode();
		}

		@Override
		public int hashCode() {
			return this.hash;
		}

		@Override
		public boolean equals(Object o) {
			if (!(o instanceof Key other) || other.hash != this.hash || other.shape.getClass() != this.shape.getClass()) return false;
			DiscreteVoxelShape a = ((VoxelShapeAccessor) this.shape).afterburner$cells(), b = ((VoxelShapeAccessor) other.shape).afterburner$cells();
			for (Direction.Axis axis : AXES) {
				if (a.getSize(axis) != b.getSize(axis) || a.firstFull(axis) != b.firstFull(axis) || a.lastFull(axis) != b.lastFull(axis)
						|| !this.shape.getCoords(axis).equals(other.shape.getCoords(axis))) {
					return false;
				}
			}
			return ((BitSetShapeAccessor) a).afterburner$storage().equals(((BitSetShapeAccessor) b).afterburner$storage());
		}
	}
}

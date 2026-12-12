package com.afterburner.collision;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import org.jspecify.annotations.Nullable;

public final class ScCellData {
	final int[] size = new int[3];
	final double[][] coords = new double[3][];
	final int[] from = new int[3];
	final int[] to = new int[3];

	public static final ScCellData NONE = new ScCellData();

	private ScCellData() {
	}

	public static @Nullable ScCellData of(DiscreteVoxelShape grid, DoubleList xs, DoubleList ys, DoubleList zs) {
		ScCellData out = new ScCellData();
		DoubleList[] lists = {xs, ys, zs};
		long cells = 1;
		for (int i = 0; i < 3; i++) {
			int n = grid.getSize(Direction.Axis.VALUES[i]);
			if (n < 1 || n > 16 || lists[i].size() != n + 1) return null;
			out.size[i] = n;
			cells *= n;
			double[] c = new double[n + 1];
			for (int k = 0; k <= n; k++) {
				c[k] = lists[i].getDouble(k);
				if (k > 0 && !(c[k - 1] <= c[k])) return null;
			}
			out.coords[i] = c;
			out.from[i] = Integer.MAX_VALUE;
			out.to[i] = Integer.MIN_VALUE;
		}
		long full = 0;
		for (int x = 0; x < out.size[0]; x++) {
			for (int y = 0; y < out.size[1]; y++) {
				for (int z = 0; z < out.size[2]; z++) {
					if (!grid.isFull(x, y, z)) continue;
					full++;
					out.from[0] = Math.min(out.from[0], x);
					out.to[0] = Math.max(out.to[0], x + 1);
					out.from[1] = Math.min(out.from[1], y);
					out.to[1] = Math.max(out.to[1], y + 1);
					out.from[2] = Math.min(out.from[2], z);
					out.to[2] = Math.max(out.to[2], z + 1);
				}
			}
		}
		if (full == 0) return null;
		long volume = (long) (out.to[0] - out.from[0]) * (out.to[1] - out.from[1]) * (out.to[2] - out.from[2]);
		return volume == full ? out : null;
	}
}

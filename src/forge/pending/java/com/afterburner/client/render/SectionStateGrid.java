package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class SectionStateGrid {
	public static final int SIZE = 18;
	public static final int COUNT = SIZE * SIZE * SIZE;

	private SectionStateGrid() {
	}

	public static int index(int gx, int gy, int gz) {
		return gx + gz * SIZE + gy * SIZE * SIZE;
	}

	public static BlockState[] fill(SectionCopy[] sections, int minSectionX, int minSectionY, int minSectionZ) {
		BlockState[] out = new BlockState[COUNT];
		int ox = (minSectionX + 1) * 16 - 1, oy = (minSectionY + 1) * 16 - 1, oz = (minSectionZ + 1) * 16 - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int gy = 0; gy < SIZE; gy++) {
			int y = oy + gy;
			int sy = (y >> 4) - minSectionY;
			for (int gz = 0; gz < SIZE; gz++) {
				int z = oz + gz;
				int sz = (z >> 4) - minSectionZ;
				int row = gz * SIZE + gy * SIZE * SIZE;
				for (int gx = 0; gx < SIZE; gx++) {
					int x = ox + gx;
					int sx = (x >> 4) - minSectionX;
					out[row + gx] = sections[sx + sy * 3 + sz * 9].getBlockState(pos.set(x, y, z));
				}
			}
		}
		return out;
	}

	public static int indexOf(int x, int y, int z, int minSectionX, int minSectionY, int minSectionZ) {
		int gx = x - ((minSectionX + 1) * 16 - 1), gy = y - ((minSectionY + 1) * 16 - 1), gz = z - ((minSectionZ + 1) * 16 - 1);
		if ((gx | gy | gz) < 0 || gx >= SIZE || gy >= SIZE || gz >= SIZE) return -1;
		return gx + gz * SIZE + gy * SIZE * SIZE;
	}
}

package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Palette;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

public final class SectionStateGrid {
	public static final int SIZE = 18;
	public static final int COUNT = SIZE * SIZE * SIZE;
	private static final int SECTION = 16 * 16 * 16;
	private static final int KEPT_IDS = 256;
	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	private static final class Scratch {
		BlockState @Nullable [] spare;
		final int[] ids = new int[SECTION];
		final BlockState[] byId = new BlockState[KEPT_IDS];
	}

	public interface Held {
		void afterburner$releaseGrid();
	}

	private SectionStateGrid() {
	}

	public static int index(int gx, int gy, int gz) {
		return gx + gz * SIZE + gy * SIZE * SIZE;
	}

	public static BlockState[] fill(SectionCopy[] sections, int minSectionX, int minSectionY, int minSectionZ) {
		return fill(new BlockState[COUNT], sections, minSectionX, minSectionY, minSectionZ);
	}

	public static BlockState[] fill(BlockState[] out, SectionCopy[] sections, int minSectionX, int minSectionY, int minSectionZ) {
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

	public static void fillShell(BlockState[] out, SectionCopy[] sections, int minSectionX, int minSectionY, int minSectionZ) {
		int ox = (minSectionX + 1) * 16 - 1, oy = (minSectionY + 1) * 16 - 1, oz = (minSectionZ + 1) * 16 - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int gy = 0; gy < SIZE; gy++) {
			int y = oy + gy;
			int sy = (y >> 4) - minSectionY;
			boolean outerY = gy == 0 || gy == SIZE - 1;
			for (int gz = 0; gz < SIZE; gz++) {
				int z = oz + gz;
				int sz = (z >> 4) - minSectionZ;
				int row = gz * SIZE + gy * SIZE * SIZE;
				int step = outerY || gz == 0 || gz == SIZE - 1 ? 1 : SIZE - 1;
				for (int gx = 0; gx < SIZE; gx += step) {
					int x = ox + gx;
					int sx = (x >> 4) - minSectionX;
					out[row + gx] = sections[sx + sy * 3 + sz * 9].getBlockState(pos.set(x, y, z));
				}
			}
		}
	}

	public static void fillMiddle(BlockState[] out, BlockState state) {
		for (int gy = 1; gy <= 16; gy++) {
			for (int gz = 1; gz <= 16; gz++) {
				int row = index(1, gy, gz);
				Arrays.fill(out, row, row + 16, state);
			}
		}
	}

	public static boolean fillMiddle(BlockState[] out, BitStorage storage, Palette<BlockState> palette) {
		if (storage.getSize() != SECTION) return false;
		if (storage.getBits() == 0) {
			fillMiddle(out, palette.valueFor(0));
			return true;
		}
		Scratch scratch = SCRATCH.get();
		int[] ids = scratch.ids;
		storage.unpack(ids);
		BlockState[] byId = scratch.byId;
		boolean keep = palette.getSize() <= KEPT_IDS;
		if (keep) Arrays.fill(byId, null);
		for (int ly = 0; ly < 16; ly++) {
			for (int lz = 0; lz < 16; lz++) {
				int from = (ly << 8) | (lz << 4);
				int row = index(1, ly + 1, lz + 1);
				for (int lx = 0; lx < 16; lx++) {
					int id = ids[from + lx];
					BlockState state;
					if (keep && id >= 0 && id < KEPT_IDS) {
						state = byId[id];
						if (state == null) byId[id] = state = palette.valueFor(id);
					} else {
						state = palette.valueFor(id);
					}
					out[row + lx] = state;
				}
			}
		}
		return true;
	}

	public static BlockState[] spare() {
		Scratch scratch = SCRATCH.get();
		BlockState[] grid = scratch.spare;
		if (grid == null) return new BlockState[COUNT];
		scratch.spare = null;
		return grid;
	}

	public static void giveBack(BlockState[] grid) {
		if (grid.length == COUNT) SCRATCH.get().spare = grid;
	}

	public static int indexOf(int x, int y, int z, int minSectionX, int minSectionY, int minSectionZ) {
		int gx = x - ((minSectionX + 1) * 16 - 1), gy = y - ((minSectionY + 1) * 16 - 1), gz = z - ((minSectionZ + 1) * 16 - 1);
		if ((gx | gy | gz) < 0 || gx >= SIZE || gy >= SIZE || gz >= SIZE) return -1;
		return gx + gz * SIZE + gy * SIZE * SIZE;
	}
}

package com.afterburner.labs.lod;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;

final class LodMip {
	private static long[] runs = new long[64];

	private LodMip() {
	}

	static LodSheet quadrant(LodWorld world, int childLevel, LodSheet child, @Nullable LodSheet oldParent, int qx, int qz) {
		LodSheet parent = new LodSheet();
		if (oldParent != null) {
			System.arraycopy(oldParent.columns, 0, parent.columns, 0, LodSheet.COLUMNS);
			System.arraycopy(oldParent.biomes, 0, parent.biomes, 0, LodSheet.COLUMNS);
		}
		int childHeight = world.heightAt(childLevel), parentHeight = world.heightAt(childLevel + 1);
		int aboveTop = LodSheet.air(world.skyLight ? 15 : 0, 0);
		Kinds kinds = world::kind;
		long[][] four = FOUR;
		for (int pz = 0; pz < 8; pz++) {
			for (int px = 0; px < 8; px++) {
				int c = pz * 2 * 16 + px * 2;
				int out = (qz * 8 + pz) * 16 + qx * 8 + px;
				if (child.columns[c] == null || child.columns[c + 1] == null
						|| child.columns[c + 16] == null || child.columns[c + 17] == null) continue;
				four[0] = child.columns[c];
				four[1] = child.columns[c + 1];
				four[2] = child.columns[c + 16];
				four[3] = child.columns[c + 17];
				parent.biomes[out] = child.biomes[c];
				parent.columns[out] = column(kinds, four, childHeight, parentHeight, aboveTop);
			}
		}
		return parent;
	}

	interface Kinds {
		byte kind(int state);
	}

	private static final int[] UPPER = new int[4], LOWER = new int[4], WATER = new int[8];
	private static final int[] AT = new int[4], WHATS = new int[8];
	private static final long[][] FOUR = new long[4][];

	static long[] column(Kinds world, long[][] children, int childHeight, int parentHeight, int aboveTop) {
		int[] at = AT, whats = WHATS;
		Arrays.fill(at, 0);
		int count = 0, runWhat = -1;
		int y = 0;
		while (y < parentHeight) {
			for (int layer = 0; layer < 2; layer++) {
				int h = y * 2 + layer;
				for (int j = 0; j < 4; j++) whats[layer * 4 + j] = childWhat(children[j], at, j, h, childHeight, aboveTop);
			}
			int what = combine(world, whats);
			if (what != runWhat) {
				if (runWhat >= 0) {
					if (count == runs.length) runs = Arrays.copyOf(runs, count * 2);
					runs[count++] = LodSheet.run(runWhat, y);
				}
				runWhat = what;
			}
			int h = y * 2 + 1, end = Integer.MAX_VALUE;
			for (int j = 0; j < 4; j++) end = Math.min(end, runEnd(children[j], at[j], h, childHeight));
			int last = end == Integer.MAX_VALUE ? parentHeight - 1 : Math.min(parentHeight - 1, (end - 2) / 2);
			if (last > y) {
				System.arraycopy(whats, 4, whats, 0, 4);
				int same = combine(world, whats);
				if (same != runWhat) {
					if (count == runs.length) runs = Arrays.copyOf(runs, count * 2);
					runs[count++] = LodSheet.run(runWhat, y + 1);
					runWhat = same;
				}
			}
			y = last + 1;
		}
		if (count == runs.length) runs = Arrays.copyOf(runs, count * 2);
		runs[count++] = LodSheet.run(runWhat, parentHeight);
		return Arrays.copyOf(runs, count);
	}

	private static int childWhat(long[] col, int[] at, int j, int h, int childHeight, int aboveTop) {
		if (h >= childHeight) return aboveTop;
		while (at[j] < col.length && LodSheet.top(col[at[j]]) <= h) at[j]++;
		return at[j] < col.length ? LodSheet.what(col[at[j]]) : aboveTop;
	}

	private static int runEnd(long[] col, int at, int h, int childHeight) {
		if (h >= childHeight || at >= col.length) return Integer.MAX_VALUE;
		return Math.min(LodSheet.top(col[at]), childHeight);
	}

	private static int combine(Kinds world, int[] whats) {
		int solids = 0, waters = 0, upperCount = 0, lowerCount = 0, maxSky = 0, maxBlock = 0;
		for (int i = 0; i < 8; i++) {
			int what = whats[i];
			int state = LodSheet.state(what);
			byte kind = world.kind(state);
			if (LodKinds.solid(kind)) {
				solids++;
				if (i >= 4) UPPER[upperCount++] = state;
				else LOWER[lowerCount++] = state;
			} else if (kind == LodKinds.WATER) {
				WATER[waters++] = state;
			} else {
				maxSky = Math.max(maxSky, LodSheet.sky(what));
				maxBlock = Math.max(maxBlock, LodSheet.blockLight(what));
			}
		}
		if (solids >= 4) {
			int state = mostCommon(UPPER, upperCount, true);
			if (state < 0) state = mostCommon(LOWER, lowerCount, true);
			if (state < 0) state = LodSheet.HIDDEN;
			return state << 8;
		}
		if (waters > 0 && waters + solids >= 4) return mostCommon(WATER, waters, false) << 8;
		return LodSheet.air(maxSky, maxBlock);
	}

	private static int mostCommon(int[] values, int n, boolean skipHidden) {
		int best = -1, bestCount = 0;
		for (int i = 0; i < n; i++) {
			int v = values[i];
			if (skipHidden && v == LodSheet.HIDDEN) continue;
			int c = 0;
			for (int j = 0; j < n; j++) if (values[j] == v) c++;
			if (c > bestCount) {
				best = v;
				bestCount = c;
			}
		}
		return best;
	}
}

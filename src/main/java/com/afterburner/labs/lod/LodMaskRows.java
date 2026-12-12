package com.afterburner.labs.lod;

import net.minecraft.server.level.ChunkTrackingView;

final class LodMaskRows {
	static final boolean ON = !"false".equalsIgnoreCase(System.getProperty("afterburner.lod.maskRows"));

	interface Cell {
		void at(int x, int z);
	}

	private LodMaskRows() {
	}

	static int half(int viewDistance, int dz) {
		long deltaZ = Math.max(0, Math.abs(dz) - 1);
		long rest = (long) viewDistance * viewDistance - deltaZ * deltaZ;
		if (rest <= 0) return -1;
		long d = (long) Math.sqrt((double) (rest - 1));
		while (d * d > rest - 1) d--;
		while ((d + 1) * (d + 1) <= rest - 1) d++;
		return (int) d + 1;
	}

	static void changed(int ox, int oz, int nx, int nz, int rd, int minX, int maxX, int minZ, int maxZ, Cell cell) {
		for (int z = minZ; z <= maxZ; z++) {
			int ho = half(rd, z - oz), hn = half(rd, z - nz);
			if (ho < 0 && hn < 0) continue;
			int ol = ox - ho, or = ox + ho, nl = nx - hn, nr = nx + hn;
			if (ho < 0) {
				range(nl, nr, minX, maxX, z, cell);
			} else if (hn < 0) {
				range(ol, or, minX, maxX, z, cell);
			} else if (or < nl || nr < ol) {
				range(ol, or, minX, maxX, z, cell);
				range(nl, nr, minX, maxX, z, cell);
			} else {
				range(Math.min(ol, nl), Math.max(ol, nl) - 1, minX, maxX, z, cell);
				range(Math.min(or, nr) + 1, Math.max(or, nr), minX, maxX, z, cell);
			}
		}
	}

	private static void range(int from, int to, int minX, int maxX, int z, Cell cell) {
		for (int x = Math.max(from, minX); x <= Math.min(to, maxX); x++) cell.at(x, z);
	}
}

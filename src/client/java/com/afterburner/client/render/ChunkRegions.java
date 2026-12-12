package com.afterburner.client.render;

import net.minecraft.core.SectionPos;

public final class ChunkRegions {
	private ChunkRegions() {
	}

	public static int slot(int sectionX, int sectionY, int sectionZ) {
		return sectionX & 7 | (sectionY & 3) << 3 | (sectionZ & 7) << 5;
	}

	public static long key(int sectionX, int sectionY, int sectionZ) {
		return SectionPos.asLong(sectionX >> 3, sectionY >> 2, sectionZ >> 3);
	}
}

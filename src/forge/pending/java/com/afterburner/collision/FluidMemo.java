package com.afterburner.collision;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public final class FluidMemo {
	private static final int MAX_SECTIONS = 4;
	private static final int MAX_BLOCKS = 1024;

	public static final class Kept {
		private final LevelChunk chunk;
		private final int x0, x1, y0, y1, z0, z1, count;
		private final LevelChunkSection[] sections;
		private final int[] changes;

		private Kept(LevelChunk chunk, int x0, int x1, int y0, int y1, int z0, int z1, LevelChunkSection[] sections, int[] changes) {
			this.chunk = chunk;
			this.x0 = x0;
			this.x1 = x1;
			this.y0 = y0;
			this.y1 = y1;
			this.z0 = z0;
			this.z1 = z1;
			this.count = sections.length;
			this.sections = sections;
			this.changes = changes;
		}
	}

	private FluidMemo() {
	}

	public static boolean matches(Kept k, LevelChunk chunk, AABB box, LevelChunkSection[] all) {
		if (k.chunk != chunk) return false;
		if (Mth.floor(box.minX) != k.x0 || Mth.floor(box.minY) != k.y0 || Mth.floor(box.minZ) != k.z0
				|| Mth.ceil(box.maxX) - 1 != k.x1 || Mth.ceil(box.maxY) - 1 != k.y1 || Mth.ceil(box.maxZ) - 1 != k.z1) return false;
		int first = chunk.getSectionIndexFromSectionY(k.y0 >> 4);
		if (first < 0 || first + k.count > all.length) return false;
		for (int i = 0; i < k.count; i++) {
			LevelChunkSection section = all[first + i];
			if (k.sections[i] != section || k.changes[i] != ((CollisionKinds.Section) section).afterburner$changes()) return false;
		}
		return true;
	}

	public static @Nullable Kept of(LevelChunk chunk, AABB box, LevelChunkSection[] all) {
		int x0 = Mth.floor(box.minX), y0 = Mth.floor(box.minY), z0 = Mth.floor(box.minZ);
		int x1 = Mth.ceil(box.maxX) - 1, y1 = Mth.ceil(box.maxY) - 1, z1 = Mth.ceil(box.maxZ) - 1;
		if (x1 < x0 || y1 < y0 || z1 < z0) return null;
		if ((long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1) > MAX_BLOCKS) return null;
		if (x0 >> 4 != chunk.getPos().x() || x1 >> 4 != chunk.getPos().x() || z0 >> 4 != chunk.getPos().z() || z1 >> 4 != chunk.getPos().z()) return null;
		int first = chunk.getSectionIndexFromSectionY(y0 >> 4), last = chunk.getSectionIndexFromSectionY(y1 >> 4);
		if (first < 0 || last >= all.length || last < first || last - first + 1 > MAX_SECTIONS) return null;
		LevelChunkSection[] sections = new LevelChunkSection[last - first + 1];
		int[] changes = new int[sections.length];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = all[first + i];
			changes[i] = ((CollisionKinds.Section) sections[i]).afterburner$changes();
		}
		return new Kept(chunk, x0, x1, y0, y1, z0, z1, sections, changes);
	}

	public static boolean boxHasNoFluid(Kept k, Entity entity) {
		int firstSectionY = k.y0 >> 4;
		for (int y = k.y0; y <= k.y1; y++) {
			LevelChunkSection section = k.sections[(y >> 4) - firstSectionY];
			for (int z = k.z0; z <= k.z1; z++) {
				for (int x = k.x0; x <= k.x1; x++) {
					if (!section.getFluidState(x & 15, y & 15, z & 15).isEmpty()) return false;
				}
			}
		}
		return true;
	}
}

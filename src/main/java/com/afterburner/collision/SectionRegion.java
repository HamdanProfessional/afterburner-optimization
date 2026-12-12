package com.afterburner.collision;

import com.afterburner.mixin.collision.LevelChunkAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class SectionRegion {
	private static final ThreadLocal<SectionRegion> SCRATCH = ThreadLocal.withInitial(SectionRegion::new);

	public static final class Snapshot {
		private final LevelChunk[] chunks;
		private final int[] chunkOf;
		private final int[] indexOf;
		private final LevelChunkSection[] sections;
		private final int[] changes;

		private Snapshot(LevelChunk[] chunks, int[] chunkOf, int[] indexOf, LevelChunkSection[] sections, int[] changes) {
			this.chunks = chunks;
			this.chunkOf = chunkOf;
			this.indexOf = indexOf;
			this.sections = sections;
			this.changes = changes;
		}

		public boolean stillValid() {
			for (LevelChunk chunk : chunks) {
				if (!((LevelChunkAccessor) chunk).afterburner$loaded()) return false;
			}
			for (int i = 0; i < sections.length; i++) {
				LevelChunkSection section = sections[i];
				if (chunks[chunkOf[i]].getSections()[indexOf[i]] != section || ((CollisionKinds.Section) section).afterburner$changes() != changes[i]) return false;
			}
			return true;
		}
	}

	private final LevelChunkSection[] sections = new LevelChunkSection[8];
	private final int[] changes = new int[8];
	private final LevelChunk[] chunks = new LevelChunk[4];
	private int count, chunkX, chunkZ, width, chunkTotal, minSection, firstIndex, perChunk;

	private SectionRegion() {
	}

	public static SectionRegion of(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
		SectionRegion r = SCRATCH.get();
		return r.gather(level, x0, y0, z0, x1, y1, z1) ? r : null;
	}

	private boolean gather(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
		int cx0 = x0 >> 4, cx1 = x1 >> 4, cz0 = z0 >> 4, cz1 = z1 >> 4;
		if (cx1 - cx0 > 1 || cz1 - cz0 > 1) return false;
		int nx = cx1 - cx0 + 1, nz = cz1 - cz0 + 1;
		int k = 0;
		int sy0 = 0, sy1 = 0;
		for (int dz = 0; dz < nz; dz++) {
			for (int dx = 0; dx < nx; dx++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx0 + dx, cz0 + dz);
				if (chunk == null) return false;
				chunks[dz * nx + dx] = chunk;
				LevelChunkSection[] all = chunk.getSections();
				sy0 = (y0 >> 4) - chunk.getMinSectionY();
				sy1 = (y1 >> 4) - chunk.getMinSectionY();
				if (sy0 < 0 || sy1 >= all.length || sy1 - sy0 > 1) return false;
				for (int sy = sy0; sy <= sy1; sy++) {
					LevelChunkSection section = all[sy];
					sections[k] = section;
					changes[k] = ((CollisionKinds.Section) section).afterburner$changes();
					k++;
				}
			}
		}
		count = k;
		firstIndex = sy0;
		perChunk = sy1 - sy0 + 1;
		chunkX = cx0;
		chunkZ = cz0;
		width = nx;
		chunkTotal = nx * nz;
		minSection = chunks[0].getMinSectionY();
		return true;
	}

	public boolean matches(Snapshot snapshot) {
		if (snapshot == null || snapshot.sections.length != count) return false;
		for (int i = 0; i < count; i++) {
			if (snapshot.sections[i] != sections[i] || snapshot.changes[i] != changes[i]) return false;
		}
		return true;
	}

	public Snapshot snapshot() {
		LevelChunkSection[] s = new LevelChunkSection[count];
		int[] c = new int[count], chunkOf = new int[count], indexOf = new int[count];
		System.arraycopy(sections, 0, s, 0, count);
		System.arraycopy(changes, 0, c, 0, count);
		for (int i = 0; i < count; i++) {
			chunkOf[i] = i / perChunk;
			indexOf[i] = firstIndex + i % perChunk;
		}
		LevelChunk[] ch = new LevelChunk[chunkTotal];
		System.arraycopy(chunks, 0, ch, 0, chunkTotal);
		return new Snapshot(ch, chunkOf, indexOf, s, c);
	}

	public boolean hasShulkerBox() {
		for (int i = 0; i < chunkTotal; i++) {
			for (BlockEntity entity : chunks[i].getBlockEntities().values()) {
				if (entity instanceof ShulkerBoxBlockEntity) return true;
			}
		}
		return false;
	}

	public boolean hasMovingPiston() {
		for (int i = 0; i < count; i++) {
			if ((((CollisionKinds.Section) sections[i]).afterburner$collisionKinds() & CollisionKinds.MOVING_PISTON) != 0) return true;
		}
		return false;
	}

	public BlockState state(int x, int y, int z) {
		LevelChunk chunk = chunks[((z >> 4) - chunkZ) * width + ((x >> 4) - chunkX)];
		return chunk.getSections()[(y >> 4) - minSection].getBlockState(x & 15, y & 15, z & 15);
	}
}

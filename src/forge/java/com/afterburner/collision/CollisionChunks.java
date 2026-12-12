package com.afterburner.collision;

import com.afterburner.mixin.collision.LevelChunkAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public final class CollisionChunks {
	private static final int SLOTS = 16;
	private static final ServerLevel[] LEVELS = new ServerLevel[SLOTS];
	private static final long[] KEYS = new long[SLOTS];
	private static final LevelChunk[] CHUNKS = new LevelChunk[SLOTS];

	private CollisionChunks() {
	}

	private static int slot(long key) {
		return (int) (key ^ key >>> 17 ^ key >>> 32) & (SLOTS - 1);
	}

	private static long key(int chunkX, int chunkZ) {
		return (long) chunkX & 0xFFFFFFFFL | (long) chunkZ << 32;
	}

	public static @Nullable LevelChunk known(ServerLevel level, int chunkX, int chunkZ) {
		long key = key(chunkX, chunkZ);
		int slot = slot(key);
		LevelChunk chunk = CHUNKS[slot];
		if (chunk != null && LEVELS[slot] == level && KEYS[slot] == key && ((LevelChunkAccessor) chunk).afterburner$loaded()) return chunk;
		return null;
	}

	public static void remember(ServerLevel level, int chunkX, int chunkZ, @Nullable BlockGetter answer) {
		if (answer == null || answer.getClass() != LevelChunk.class) return;
		long key = key(chunkX, chunkZ);
		int slot = slot(key);
		LEVELS[slot] = level;
		KEYS[slot] = key;
		CHUNKS[slot] = (LevelChunk) answer;
	}
}

package com.afterburner.redstone;

import com.afterburner.Features;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.Arrays;

public final class RsWireMemo {
	private static final int BITS = 16;
	private static final int MAX = 8;
	private static long[] keys;
	private static long[] signatures;
	private static int[] counts;
	private static byte[] values;
	private static int[] reads;
	public static final int[] BIT = new int[125];
	public static final int OUTSIDE = 1 << 25;
	static {
		int next = 0;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -2; dz <= 2; dz++) {
					BIT[(dx + 2) * 25 + (dy + 2) * 5 + dz + 2] = Math.abs(dx) + Math.abs(dy) + Math.abs(dz) <= 2 ? 1 << next++ : OUTSIDE;
				}
			}
		}
	}
	private static Level level;
	private static BlockPos.MutableBlockPos origin = new BlockPos.MutableBlockPos();
	public static long hits, stores, misses, recovered;

	private static final RsSectionVersion[] SECTIONS = new RsSectionVersion[MAX];
	private static final int[] NOW = new int[MAX];
	private static final int[] CX = new int[MAX], CY = new int[MAX], CZ = new int[MAX];
	private static int sectionCount;
	private static long signature;
	private static int token;
	private static final boolean NEAR = Features.WIRE_MEMO_NEAR.enabled();

	private RsWireMemo() {
	}

	public static boolean taints(BlockState state) {
		return state.hasBlockEntity() || !GAME_BLOCK.get(state.getBlock().getClass());
	}

	private static final ClassValue<Boolean> GAME_BLOCK = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return type.getName().startsWith("net.minecraft.");
		}
	};

	private static int slot(long key) {
		return (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
	}

	public static int begin(Level level, BlockPos pos) {
		int x = pos.getX(), y = pos.getY(), z = pos.getZ();
		int cx0 = (x - 2) >> 4, cx1 = (x + 2) >> 4, cz0 = (z - 2) >> 4, cz1 = (z + 2) >> 4;
		int minY = Math.max(y - 2, level.getMinBuildHeight()), maxY = Math.min(y + 2, (level.getMaxBuildHeight() - 1));
		long h = 1469598103934665603L;
		int n = 0;
		for (int cx = cx0; cx <= cx1; cx++) {
			for (int cz = cz0; cz <= cz1; cz++) {
				ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
				if (chunk == null) {
					end();
					return 0;
				}
				int last = chunk.getSectionIndex(maxY);
				for (int sy = chunk.getSectionIndex(minY); sy <= last; sy++) {
					LevelChunkSection section = chunk.getSection(sy);
					if (!(section instanceof RsSectionVersion v) || n == MAX) {
						end();
						return 0;
					}
					int base = chunk.getSectionYFromSectionIndex(sy) << 4;
					int count = v.afterburner$count();
					h = (h ^ v.afterburner$uid()) * 1099511628211L;
					SECTIONS[n] = v;
					NOW[n] = count;
					CX[n] = x - (cx << 4);
					CY[n] = y - base;
					CZ[n] = z - (cz << 4);
					n++;
				}
			}
		}
		sectionCount = n;
		RsWireMemo.level = level;
		origin.set(x, y, z);
		signature = h;
		if (++token == 0) token = 1;
		return token;
	}

	public static void end() {
		level = null;
		Arrays.fill(SECTIONS, null);
	}

	public static int lookup(int token, long key) {
		if (keys == null || token != RsWireMemo.token) return -1;
		int slot = slot(key);
		if (keys[slot] == key && signatures[slot] == signature && values[slot] >= 0) {
			int n = sectionCount, base = slot * MAX;
			boolean moved = false;
			for (int i = 0; i < n; i++) {
				int was = counts[base + i];
				if (was == NOW[i]) continue;
				int near = NEAR ? SECTIONS[i].afterburner$changedNear(was, CX[i], CY[i], CZ[i], reads[slot]) : 1;
				if (near == 2 && level.getBlockState(origin).getBlock().getClass() == RedStoneWireBlock.class) near = 0;
				if (near != 0) {
					misses++;
					return -1;
				}
				moved = true;
			}
			if (moved) {
				System.arraycopy(NOW, 0, counts, base, n);
				recovered++;
			}
			hits++;
			return values[slot];
		}
		misses++;
		return -1;
	}

	public static void store(int token, long key, int strength, int readMask) {
		if (token != RsWireMemo.token || (readMask & OUTSIDE) != 0) return;
		if (keys == null) {
			keys = new long[1 << BITS];
			signatures = new long[1 << BITS];
			counts = new int[MAX << BITS];
			values = new byte[1 << BITS];
			reads = new int[1 << BITS];
			Arrays.fill(values, (byte) -1);
		}
		int slot = slot(key);
		keys[slot] = key;
		signatures[slot] = signature;
		System.arraycopy(NOW, 0, counts, slot * MAX, sectionCount);
		values[slot] = (byte) strength;
		reads[slot] = readMask;
		stores++;
	}

	public static String summary() {
		return String.format("Wire memo: %,d remembered answers used (%,d of them after a change elsewhere in the sections), %,d looked for in vain, %,d stored", hits, recovered, misses, stores);
	}

	public static long sectionSignature(Level level, BlockPos pos) {
		int token = begin(level, pos);
		if (token == 0) return -1;
		long h = signature;
		for (int i = 0; i < sectionCount; i++) h = (h ^ NOW[i]) * 1099511628211L;
		end();
		return h == -1 ? 0 : h;
	}
}

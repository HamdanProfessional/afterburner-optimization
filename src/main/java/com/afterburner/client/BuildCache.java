package com.afterburner.client;

import com.afterburner.Checks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.Biome;

public final class BuildCache {
	public interface Holder {
		BuildCache ab$buildCache();

		void ab$setBuildCache(BuildCache cache);
	}

	public static final int GRASS = 0, FOLIAGE = 1, WATER = 2;

	private static final ThreadLocal<BuildCache> PER_THREAD = ThreadLocal.withInitial(BuildCache::new);
	private static final int SIZE = 18, AREA = SIZE * SIZE * SIZE;

	private int x0, y0, z0;
	private int build;
	private final int[] light = new int[AREA * 2];
	private final int[] lightBuild = new int[AREA * 2];
	private final int[] spot = new int[AREA * 3];
	private final int[] spotBuild = new int[AREA * 3];
	private final int[] blend = new int[4096 * 3];
	private final int[] blendBuild = new int[4096 * 3];
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

	private BuildCache() {
	}

	public static void begin(Object view, BlockPos origin) {
		if (!(view instanceof Holder)) return;
		BuildCache cache = PER_THREAD.get();
		if (++cache.build == 0) {
			java.util.Arrays.fill(cache.lightBuild, 0);
			java.util.Arrays.fill(cache.spotBuild, 0);
			java.util.Arrays.fill(cache.blendBuild, 0);
			cache.build = 1;
		}
		cache.x0 = origin.getX() - 1;
		cache.y0 = origin.getY() - 1;
		cache.z0 = origin.getZ() - 1;
		((Holder) view).ab$setBuildCache(cache);
	}

	public static void end(Object view) {
		if (view instanceof Holder) ((Holder) view).ab$setBuildCache(null);
	}

	public static BuildCache of(IBlockAccess view) {
		return view instanceof Holder ? ((Holder) view).ab$buildCache() : null;
	}

	private int index(int x, int y, int z) {
		int dx = x - x0, dy = y - y0, dz = z - z0;
		if (dx < 0 || dy < 0 || dz < 0 || dx >= SIZE || dy >= SIZE || dz >= SIZE) return -1;
		return (dy * SIZE + dz) * SIZE + dx;
	}

	public int light(EnumSkyBlock type, BlockPos pos) {
		int i = index(pos.getX(), pos.getY(), pos.getZ());
		if (i < 0) return -1;
		i = i * 2 + type.ordinal();
		return lightBuild[i] == build ? light[i] : -1;
	}

	public void keepLight(EnumSkyBlock type, BlockPos pos, int value) {
		int i = index(pos.getX(), pos.getY(), pos.getZ());
		if (i < 0) return;
		i = i * 2 + type.ordinal();
		light[i] = value;
		lightBuild[i] = build;
	}

	public int blend(IBlockAccess view, BlockPos pos, int kind) {
		int dx = pos.getX() - x0 - 1, dy = pos.getY() - y0 - 1, dz = pos.getZ() - z0 - 1;
		if (dx < 0 || dy < 0 || dz < 0 || dx > 15 || dy > 15 || dz > 15) return -1;
		int i = kind * 4096 + (dy << 8 | dz << 4 | dx);
		if (blendBuild[i] == build) {
			if (Checks.BUILD_CACHE.on) check(view, pos, kind, blend[i]);
			return blend[i];
		}
		int r = 0, g = 0, b = 0;
		for (int z = -1; z <= 1; z++) {
			for (int x = -1; x <= 1; x++) {
				int c = spot(view, pos.getX() + x, pos.getY(), pos.getZ() + z, kind);
				r += (c & 0xFF0000) >> 16;
				g += (c & 0xFF00) >> 8;
				b += c & 0xFF;
			}
		}
		int result = (r / 9 & 255) << 16 | (g / 9 & 255) << 8 | b / 9 & 255;
		blend[i] = result;
		blendBuild[i] = build;
		return result;
	}

	private int spot(IBlockAccess view, int x, int y, int z, int kind) {
		int i = index(x, y, z) * 3 + kind;
		if (spotBuild[i] == build) return spot[i];
		int c = colour(view, at.setPos(x, y, z), kind);
		spot[i] = c;
		spotBuild[i] = build;
		return c;
	}

	private static int colour(IBlockAccess view, BlockPos.MutableBlockPos pos, int kind) {
		Biome biome = view.getBiome(pos);
		switch (kind) {
			case GRASS:
				return biome.getGrassColorAtPos(pos);
			case FOLIAGE:
				return biome.getFoliageColorAtPos(pos);
			default:
				return biome.getWaterColor();
		}
	}

	private static void check(IBlockAccess view, BlockPos pos, int kind, int kept) {
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		int r = 0, g = 0, b = 0;
		for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(pos.add(-1, 0, -1), pos.add(1, 0, 1))) {
			int c = colour(view, m.setPos(p), kind);
			r += (c & 0xFF0000) >> 16;
			g += (c & 0xFF00) >> 8;
			b += c & 0xFF;
		}
		int fresh = (r / 9 & 255) << 16 | (g / 9 & 255) << 8 | b / 9 & 255;
		Checks.BUILD_CACHE.count(fresh == kept, "colour " + kind + " at " + pos + ": kept " + Integer.toHexString(kept) + ", fresh " + Integer.toHexString(fresh));
	}
}

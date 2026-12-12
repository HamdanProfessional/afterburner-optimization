package com.afterburner.entity;

import com.afterburner.Checks;
import com.afterburner.DevCounters;
import com.afterburner.world.KindCounts;
import com.afterburner.world.SectionKinds;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

public final class FluidMemo {
	public interface Holder {
		FluidMemo ab$fluidMemo();

		void ab$setFluidMemo(FluidMemo memo);
	}

	private World world;
	private long time;
	private int x0, y0, z0, x1, y1, z1;
	private int sy0, sy1;
	private final Chunk[] chunks = new Chunk[4];
	private int chunkCount;

	public static boolean none(Entity entity, World world, AxisAlignedBB box) {
		if (!SectionCounts.plainWorld(world) || !SectionKinds.ready() || world.getWorldType() == net.minecraft.world.WorldType.DEBUG_ALL_BLOCK_STATES) return false;
		int x0 = MathHelper.floor(box.minX), x1 = MathHelper.ceil(box.maxX) - 1;
		int y0 = MathHelper.floor(box.minY), y1 = MathHelper.ceil(box.maxY) - 1;
		int z0 = MathHelper.floor(box.minZ), z1 = MathHelper.ceil(box.maxZ) - 1;
		if (x1 < x0 || y1 < y0 || z1 < z0 || y1 < 0 || y0 > 255) return false;
		if (DevCounters.ON) DevCounters.FLUID_MEMO_ASKS.increment();
		Holder holder = (Holder) entity;
		FluidMemo memo = holder.ab$fluidMemo();
		if (memo != null && memo.world == world && memo.x0 <= x0 && memo.y0 <= y0 && memo.z0 <= z0 && memo.x1 >= x1 && memo.y1 >= y1 && memo.z1 >= z1
				&& memo.valid()) {
			if (DevCounters.ON) DevCounters.FLUID_MEMO_HITS.increment();
			return checked(world, x0, y0, z0, x1, y1, z1, "kept");
		}
		int cx0 = x0 >> 4, cx1 = x1 >> 4, cz0 = z0 >> 4, cz1 = z1 >> 4;
		if ((cx1 - cx0 + 1) * (cz1 - cz0 + 1) > 4) return false;
		if (memo == null) holder.ab$setFluidMemo(memo = new FluidMemo());
		memo.world = null;
		int sy0 = MathHelper.clamp(y0 >> 4, 0, 15), sy1 = MathHelper.clamp(y1 >> 4, 0, 15);
		int n = 0;
		boolean fluidNear = false;
		for (int cx = cx0; cx <= cx1; cx++) {
			for (int cz = cz0; cz <= cz1; cz++) {
				Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
				if (chunk == null) {
					java.util.Arrays.fill(memo.chunks, null);
					return false;
				}
				memo.chunks[n++] = chunk;
				ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
				for (int sy = sy0; sy <= sy1; sy++) {
					ExtendedBlockStorage section = sections[sy];
					if (section != Chunk.NULL_BLOCK_STORAGE && SectionKinds.count(section, SectionKinds.FLUID) != 0) fluidNear = true;
				}
			}
		}
		long time = SectionKinds.CLOCK.get();
		if (fluidNear) {
			int ya = Math.max(y0, 0), yb = Math.min(y1, 255);
			for (int i = 0; i < n; i++) {
				Chunk chunk = memo.chunks[i];
				int xa = Math.max(x0, chunk.x << 4), xb = Math.min(x1, (chunk.x << 4) + 15);
				int za = Math.max(z0, chunk.z << 4), zb = Math.min(z1, (chunk.z << 4) + 15);
				for (int x = xa; x <= xb; x++) {
					for (int z = za; z <= zb; z++) {
						for (int y = ya; y <= yb; y++) {
							if ((SectionKinds.kindsOf(chunk.getBlockState(x, y, z)) & SectionKinds.FLUID) != 0) {
								java.util.Arrays.fill(memo.chunks, null);
								return false;
							}
						}
					}
				}
			}
		}
		for (int i = n; i < 4; i++) memo.chunks[i] = null;
		memo.chunkCount = n;
		memo.time = time;
		memo.x0 = x0;
		memo.y0 = y0;
		memo.z0 = z0;
		memo.x1 = x1;
		memo.y1 = y1;
		memo.z1 = z1;
		memo.sy0 = sy0;
		memo.sy1 = sy1;
		memo.world = world;
		return checked(world, x0, y0, z0, x1, y1, z1, "found");
	}

	private boolean valid() {
		for (int i = 0; i < chunkCount; i++) {
			Chunk chunk = chunks[i];
			if (!chunk.isLoaded()) return false;
			ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
			for (int sy = sy0; sy <= sy1; sy++) {
				ExtendedBlockStorage section = sections[sy];
				if (section != Chunk.NULL_BLOCK_STORAGE && ((KindCounts) section).ab$fluidStamp() > time) return false;
			}
		}
		return true;
	}

	private static boolean checked(World world, int x0, int y0, int z0, int x1, int y1, int z1, String how) {
		if (!Checks.FLUID_MEMO.on) return true;
		boolean any = SectionKinds.anyIn(world, x0, Math.max(y0, 0), z0, x1, Math.min(y1, 255), z1, SectionKinds.FLUID);
		Checks.FLUID_MEMO.count(!any, "fluid in " + x0 + "," + y0 + "," + z0 + " to " + x1 + "," + y1 + "," + z1 + " where the memo (" + how + ") has none");
		return !any;
	}
}

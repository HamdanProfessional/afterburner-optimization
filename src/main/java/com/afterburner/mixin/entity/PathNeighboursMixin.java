package com.afterburner.mixin.entity;

import com.afterburner.Checks;
import com.afterburner.entity.SectionCounts;
import com.afterburner.world.SectionKinds;
import net.minecraft.pathfinding.PathNodeType;
import net.minecraft.pathfinding.WalkNodeProcessor;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WalkNodeProcessor.class)
public abstract class PathNeighboursMixin {
	@Inject(method = "checkNeighborBlocks", at = @At("HEAD"), cancellable = true)
	private void ab$noDanger(IBlockAccess access, int x, int y, int z, PathNodeType type, CallbackInfoReturnable<PathNodeType> cir) {
		if (type != PathNodeType.WALKABLE) return;
		if (!ab$safe(access, x, y, z)) return;
		if (Checks.SECTION_KINDS.on) {
			boolean any = false;
			for (int i = -1; i <= 1 && !any; i++) {
				for (int j = -1; j <= 1; j++) {
					if ((i != 0 || j != 0)
							&& (SectionKinds.kindsOf(access.getBlockState(new net.minecraft.util.math.BlockPos(x + i, y, z + j))) & SectionKinds.PATH) != 0) {
						any = true;
						break;
					}
				}
			}
			Checks.SECTION_KINDS.count(!any, "path danger next to " + x + "," + y + "," + z + " where the sections count none");
			if (any) return;
		}
		cir.setReturnValue(type);
	}

	@Unique
	private static boolean ab$safe(IBlockAccess access, int x, int y, int z) {
		if (y < 0 || y > 255) return true;
		if (access instanceof ChunkCache && access.getClass() == ChunkCache.class) {
			if (!SectionKinds.ready()) return false;
			ChunkCacheAccessor cache = (ChunkCacheAccessor) access;
			Chunk[][] chunks = cache.ab$chunks();
			int baseX = cache.ab$chunkX(), baseZ = cache.ab$chunkZ();
			for (int cx = (x - 1) >> 4; cx <= (x + 1) >> 4; cx++) {
				int i = cx - baseX;
				if (i < 0 || i >= chunks.length) continue;
				for (int cz = (z - 1) >> 4; cz <= (z + 1) >> 4; cz++) {
					int j = cz - baseZ;
					if (j < 0 || j >= chunks[i].length) continue;
					Chunk chunk = chunks[i][j];
					if (chunk == null) continue;
					if (chunk.getWorld().getWorldType() == net.minecraft.world.WorldType.DEBUG_ALL_BLOCK_STATES) return false;
					ExtendedBlockStorage section = chunk.getBlockStorageArray()[y >> 4];
					if (section != Chunk.NULL_BLOCK_STORAGE && SectionKinds.count(section, SectionKinds.PATH) != 0) return false;
				}
			}
			return true;
		}
		if (access instanceof World && SectionCounts.plainWorld((World) access)) {
			return SectionKinds.noneIn((World) access, x - 1, y, z - 1, x + 1, y, z + 1, SectionKinds.PATH);
		}
		return false;
	}
}

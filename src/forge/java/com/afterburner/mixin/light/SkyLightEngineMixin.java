package com.afterburner.mixin.light;

import com.afterburner.light.LightStorageAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@SuppressWarnings("rawtypes")
@Mixin(SkyLightEngine.class)
public abstract class SkyLightEngineMixin extends LightEngine {
	@Shadow
	@Final
	private BlockPos.MutableBlockPos mutablePos;

	private SkyLightEngineMixin() {
		super(null, null);
	}

	@Shadow
	private int countEmptySectionsBelowIfAtBorder(long blockNode) {
		throw new AssertionError();
	}

	@Shadow
	private void propagateFromEmptySections(long toNode, Direction propagationDirection, int toLevel, boolean increase, int emptySectionsBelow) {
		throw new AssertionError();
	}

	@Overwrite
	@Override
	public void propagateIncrease(long fromNode, long increaseData, int fromLevel) {
		LightStorageAccess light = (LightStorageAccess) storage;
		BlockState fromState = null;
		int fx = BlockPos.getX(fromNode), fy = BlockPos.getY(fromNode), fz = BlockPos.getZ(fromNode);
		boolean atBorder = afterburner$atBorder(fx, fy, fz);
		int emptySectionsBelow = -1;
		long fromSection = SectionPos.asLong(fx >> 4, fy >> 4, fz >> 4);
		for (Direction direction : PROPAGATION_DIRECTIONS) {
			if (!LightEngine.QueueEntry.shouldPropagateInDirection(increaseData, direction)) continue;
			int tx = fx + direction.getStepX(), ty = fy + direction.getStepY(), tz = fz + direction.getStepZ();
			long toSection = ((tx ^ fx) | (ty ^ fy) | (tz ^ fz)) >>> 4 == 0 ? fromSection : SectionPos.asLong(tx >> 4, ty >> 4, tz >> 4);
			DataLayer layer = light.afterburner$layer(toSection);
			if (layer == null) continue;
			int toLevel = layer.get(tx & 15, ty & 15, tz & 15);
			if (fromLevel - 1 <= toLevel) continue;
			BlockState toState = getState(mutablePos.set(tx, ty, tz));
			int newToLevel = fromLevel - getOpacity(toState, mutablePos);
			if (newToLevel <= toLevel) continue;
			if (fromState == null) {
				fromState = LightEngine.QueueEntry.isFromEmptyShape(increaseData) ? Blocks.AIR.defaultBlockState() : getState(mutablePos.set(fx, fy, fz));
			}
			long toNode = BlockPos.asLong(tx, ty, tz);
			if (shapeOccludes(fromNode, fromState, toNode, toState, direction)) continue;
			light.afterburner$set(toNode, newToLevel);
			if (newToLevel > 1) {
				enqueueIncrease(toNode, LightEngine.QueueEntry.increaseSkipOneDirection(newToLevel, isEmptyShape(toState), direction.getOpposite()));
			}
			if (atBorder && afterburner$crossedSectionEdge(direction, tx & 15, tz & 15)) {
				if (emptySectionsBelow < 0) emptySectionsBelow = countEmptySectionsBelowIfAtBorder(fromNode);
				propagateFromEmptySections(toNode, direction, newToLevel, true, emptySectionsBelow);
			}
		}
	}

	@Overwrite
	@Override
	public void propagateDecrease(long fromNode, long decreaseData) {
		LightStorageAccess light = (LightStorageAccess) storage;
		int oldFromLevel = LightEngine.QueueEntry.getFromLevel(decreaseData);
		int fx = BlockPos.getX(fromNode), fy = BlockPos.getY(fromNode), fz = BlockPos.getZ(fromNode);
		boolean atBorder = afterburner$atBorder(fx, fy, fz);
		int emptySectionsBelow = -1;
		long fromSection = SectionPos.asLong(fx >> 4, fy >> 4, fz >> 4);
		for (Direction direction : PROPAGATION_DIRECTIONS) {
			if (!LightEngine.QueueEntry.shouldPropagateInDirection(decreaseData, direction)) continue;
			int tx = fx + direction.getStepX(), ty = fy + direction.getStepY(), tz = fz + direction.getStepZ();
			long toSection = ((tx ^ fx) | (ty ^ fy) | (tz ^ fz)) >>> 4 == 0 ? fromSection : SectionPos.asLong(tx >> 4, ty >> 4, tz >> 4);
			DataLayer layer = light.afterburner$layer(toSection);
			if (layer == null) continue;
			int toLevel = layer.get(tx & 15, ty & 15, tz & 15);
			if (toLevel == 0) continue;
			long toNode = BlockPos.asLong(tx, ty, tz);
			if (toLevel <= oldFromLevel - 1) {
				light.afterburner$set(toNode, 0);
				enqueueDecrease(toNode, LightEngine.QueueEntry.decreaseSkipOneDirection(toLevel, direction.getOpposite()));
				if (atBorder && afterburner$crossedSectionEdge(direction, tx & 15, tz & 15)) {
					if (emptySectionsBelow < 0) emptySectionsBelow = countEmptySectionsBelowIfAtBorder(fromNode);
					propagateFromEmptySections(toNode, direction, toLevel, false, emptySectionsBelow);
				}
			} else {
				enqueueIncrease(toNode, LightEngine.QueueEntry.increaseOnlyOneDirection(toLevel, false, direction.getOpposite()));
			}
		}
	}

	@Unique
	private static boolean afterburner$atBorder(int x, int y, int z) {
		if ((y & 15) != 0) return false;
		int lx = x & 15, lz = z & 15;
		return lx == 0 || lx == 15 || lz == 0 || lz == 15;
	}

	@Unique
	private static boolean afterburner$crossedSectionEdge(Direction direction, int x, int z) {
		return switch (direction) {
			case NORTH -> z == 15;
			case SOUTH -> z == 0;
			case WEST -> x == 15;
			case EAST -> x == 0;
			default -> false;
		};
	}

	@WrapOperation(method = "getLowestSourceY", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/lighting/SkyLightEngine;getChunkSources(II)Lnet/minecraft/world/level/lighting/ChunkSkyLightSources;"))
	private @Nullable ChunkSkyLightSources afterburner$sources(SkyLightEngine engine, int chunkX, int chunkZ, Operation<ChunkSkyLightSources> original) {
		LightChunk chunk = getChunk(chunkX, chunkZ);
		return chunk != null ? chunk.getSkyLightSources() : null;
	}
}

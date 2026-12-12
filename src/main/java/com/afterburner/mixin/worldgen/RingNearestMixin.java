package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.LazyRings;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;

@Mixin(ChunkGenerator.class)
public abstract class RingNearestMixin {
	@Shadow
	private static Pair<BlockPos, Holder<Structure>> getStructureGeneratingAt(Set<Holder<Structure>> structures, LevelReader level,
			StructureManager structureManager, boolean createReference, StructurePlacement config, ChunkPos chunkTarget) {
		throw new AssertionError();
	}

	@WrapMethod(method = "getNearestGeneratedStructure(Ljava/util/Set;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/level/levelgen/structure/placement/ConcentricRingsStructurePlacement;)Lcom/mojang/datafixers/util/Pair;")
	private Pair<BlockPos, Holder<Structure>> afterburner$nearest(Set<Holder<Structure>> structures, ServerLevel level, StructureManager structureManager,
			BlockPos pos, boolean createReference, ConcentricRingsStructurePlacement rings, Operation<Pair<BlockPos, Holder<Structure>>> original) {
		LazyRings.Ring ring = createReference ? null : LazyRings.ring(level.getChunkSource().getGeneratorState(), rings);
		if (ring == null) return original.call(structures, level, structureManager, pos, createReference, rings);
		int n = ring.size();
		Integer[] order = new Integer[n];
		double[] bound = new double[n];
		for (int i = 0; i < n; i++) {
			order[i] = i;
			bound[i] = ring.nearest(i, pos);
		}
		Arrays.sort(order, Comparator.comparingDouble(i -> bound[i]));
		Pair<BlockPos, Holder<Structure>> best = null;
		double bestDist = Double.MAX_VALUE;
		int bestIndex = Integer.MAX_VALUE;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int i : order) {
			if (best != null && bound[i] > bestDist) break;
			ChunkPos place;
			try {
				place = ring.place(i);
			} catch (RuntimeException e) {
				return original.call(structures, level, structureManager, pos, createReference, rings);
			}
			if (LazyRings.broken()) {
				return original.call(structures, level, structureManager, pos, createReference, rings);
			}
			at.set(SectionPos.sectionToBlockCoord(place.x(), 8), 32, SectionPos.sectionToBlockCoord(place.z(), 8));
			double dist = at.distSqr(pos);
			if (best == null || dist < bestDist || dist == bestDist && i < bestIndex) {
				Pair<BlockPos, Holder<Structure>> generating = getStructureGeneratingAt(structures, level, structureManager, false, rings, place);
				if (generating != null) {
					best = generating;
					bestDist = dist;
					bestIndex = i;
				}
			}
		}
		return best;
	}
}

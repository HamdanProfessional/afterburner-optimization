package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.LazyRings;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ConcentricRingsStructurePlacement.class)
public abstract class RingPlacementMixin {
	@WrapMethod(method = "isPlacementChunk")
	private boolean afterburner$near(ChunkGeneratorStructureState state, int x, int z, Operation<Boolean> original) {
		Boolean place = LazyRings.isPlace(state, (ConcentricRingsStructurePlacement) (Object) this, x, z);
		return place != null ? place : original.call(state, x, z);
	}
}

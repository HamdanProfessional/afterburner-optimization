package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

@FunctionalInterface
public interface LegacyStructurePlacementType<P extends StructurePlacement> {
    LegacyStructurePlacementType<RandomSpreadStructurePlacement> RANDOM_SPREAD = () -> RandomSpreadStructurePlacement.CODEC;

    LegacyStructurePlacementType<ConcentricRingsStructurePlacement> CONCENTRIC_RINGS = () -> ConcentricRingsStructurePlacement.CODEC;

    MapCodec<P> codec();
}

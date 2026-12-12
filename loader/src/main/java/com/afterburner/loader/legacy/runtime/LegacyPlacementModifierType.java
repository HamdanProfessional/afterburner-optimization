package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.BlockPredicateFilter;
import net.minecraft.world.level.levelgen.placement.CountOnEveryLayerPlacement;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.EnvironmentScanPlacement;
import net.minecraft.world.level.levelgen.placement.FixedPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.NoiseBasedCountPlacement;
import net.minecraft.world.level.levelgen.placement.NoiseThresholdCountPlacement;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.placement.SurfaceRelativeThresholdFilter;
import net.minecraft.world.level.levelgen.placement.SurfaceWaterDepthFilter;

public interface LegacyPlacementModifierType<P extends PlacementModifier> {
    MapCodec<P> codec();

    LegacyPlacementModifierType<BlockPredicateFilter> BLOCK_PREDICATE_FILTER = fixed(BlockPredicateFilter.CODEC);
    LegacyPlacementModifierType<RarityFilter> RARITY_FILTER = fixed(RarityFilter.CODEC);
    LegacyPlacementModifierType<SurfaceRelativeThresholdFilter> SURFACE_RELATIVE_THRESHOLD_FILTER =
            fixed(SurfaceRelativeThresholdFilter.CODEC);
    LegacyPlacementModifierType<SurfaceWaterDepthFilter> SURFACE_WATER_DEPTH_FILTER =
            fixed(SurfaceWaterDepthFilter.CODEC);
    LegacyPlacementModifierType<BiomeFilter> BIOME_FILTER = fixed(BiomeFilter.CODEC);
    LegacyPlacementModifierType<CountPlacement> COUNT = fixed(CountPlacement.CODEC);
    LegacyPlacementModifierType<NoiseBasedCountPlacement> NOISE_BASED_COUNT = fixed(NoiseBasedCountPlacement.CODEC);
    LegacyPlacementModifierType<NoiseThresholdCountPlacement> NOISE_THRESHOLD_COUNT =
            fixed(NoiseThresholdCountPlacement.CODEC);
    LegacyPlacementModifierType<CountOnEveryLayerPlacement> COUNT_ON_EVERY_LAYER =
            fixed(CountOnEveryLayerPlacement.CODEC);
    LegacyPlacementModifierType<EnvironmentScanPlacement> ENVIRONMENT_SCAN = fixed(EnvironmentScanPlacement.CODEC);
    LegacyPlacementModifierType<HeightmapPlacement> HEIGHTMAP = fixed(HeightmapPlacement.CODEC);
    LegacyPlacementModifierType<HeightRangePlacement> HEIGHT_RANGE = fixed(HeightRangePlacement.CODEC);
    LegacyPlacementModifierType<InSquarePlacement> IN_SQUARE = fixed(InSquarePlacement.CODEC);
    LegacyPlacementModifierType<FixedPlacement> FIXED_PLACEMENT = fixed(FixedPlacement.CODEC);

    static <P extends PlacementModifier> LegacyPlacementModifierType<P> fixed(final MapCodec<P> codec) {
        return new Fixed<>(codec);
    }

    record Fixed<P extends PlacementModifier>(MapCodec<P> codec) implements LegacyPlacementModifierType<P> {
    }
}

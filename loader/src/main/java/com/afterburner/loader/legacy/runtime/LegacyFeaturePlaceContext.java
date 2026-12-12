package com.afterburner.loader.legacy.runtime;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

public class LegacyFeaturePlaceContext<FC extends LegacyFeatureConfiguration> {
    private final Optional<Feature> topFeature;
    private final WorldGenLevel level;
    private final ChunkGenerator chunkGenerator;
    private final RandomSource random;
    private final BlockPos origin;
    private final FC config;

    public LegacyFeaturePlaceContext(final Optional<Feature> topFeature, final WorldGenLevel level,
            final ChunkGenerator chunkGenerator, final RandomSource random, final BlockPos origin, final FC config) {
        this.topFeature = topFeature;
        this.level = level;
        this.chunkGenerator = chunkGenerator;
        this.random = random;
        this.origin = origin;
        this.config = config;
    }

    public Optional<Feature> topFeature() {
        return topFeature;
    }

    public WorldGenLevel level() {
        return level;
    }

    public ChunkGenerator chunkGenerator() {
        return chunkGenerator;
    }

    public RandomSource random() {
        return random;
    }

    public BlockPos origin() {
        return origin;
    }

    public FC config() {
        return config;
    }
}

package com.afterburner.loader.legacy.runtime;

import java.util.Objects;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

public final class LegacyConfiguredFeature<FC extends LegacyFeatureConfiguration> implements Feature {
    private final LegacyFeature<FC> feature;
    private final FC config;

    public LegacyConfiguredFeature(final LegacyFeature<FC> feature, final FC config) {
        this.feature = feature;
        this.config = config;
    }

    @Override
    public MapCodec<? extends Feature> codec() {
        return feature;
    }

    @Override
    public boolean place(final WorldGenLevel level, final ChunkGenerator chunkGenerator, final RandomSource random,
            final BlockPos origin) {
        return feature.place(config, level, chunkGenerator, random, origin);
    }

    @Override
    public Stream<Holder<Feature>> getSubFeatures() {
        return config.getFeatures().map(Holder::direct);
    }

    public LegacyFeature<FC> legacyFeature() {
        return feature;
    }

    public FC legacyConfig() {
        return config;
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof LegacyConfiguredFeature<?> that
                && feature == that.feature && Objects.equals(config, that.config);
    }

    @Override
    public int hashCode() {
        return 31 * System.identityHashCode(feature) + Objects.hashCode(config);
    }

    @Override
    public String toString() {
        return "ConfiguredFeature[" + feature + ", " + config + "]";
    }
}

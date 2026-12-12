package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.DualNoiseProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.NoiseProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.NoiseThresholdProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.RandomizedIntStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.RotatedBlockProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider;

public class LegacyBlockStateProviderType<P extends BlockStateProvider> {
    private final MapCodec<P> codec;

    public LegacyBlockStateProviderType(final MapCodec<P> codec) {
        this.codec = codec;
    }

    public MapCodec<P> codec() {
        return codec;
    }

    @Override
    public String toString() {
        return "LegacyBlockStateProviderType[" + codec + "]";
    }

    public static final LegacyBlockStateProviderType<SimpleStateProvider> SIMPLE_STATE_PROVIDER =
            new LegacyBlockStateProviderType<>(SimpleStateProvider.CODEC);
    public static final LegacyBlockStateProviderType<WeightedStateProvider> WEIGHTED_STATE_PROVIDER =
            new LegacyBlockStateProviderType<>(WeightedStateProvider.CODEC);
    public static final LegacyBlockStateProviderType<NoiseThresholdProvider> NOISE_THRESHOLD_PROVIDER =
            new LegacyBlockStateProviderType<>(NoiseThresholdProvider.CODEC);
    public static final LegacyBlockStateProviderType<NoiseProvider> NOISE_PROVIDER =
            new LegacyBlockStateProviderType<>(NoiseProvider.CODEC);
    public static final LegacyBlockStateProviderType<DualNoiseProvider> DUAL_NOISE_PROVIDER =
            new LegacyBlockStateProviderType<>(DualNoiseProvider.CODEC);
    public static final LegacyBlockStateProviderType<RotatedBlockProvider> ROTATED_BLOCK_PROVIDER =
            new LegacyBlockStateProviderType<>(RotatedBlockProvider.CODEC);
    public static final LegacyBlockStateProviderType<RandomizedIntStateProvider> RANDOMIZED_INT_STATE_PROVIDER =
            new LegacyBlockStateProviderType<>(RandomizedIntStateProvider.CODEC);
}

package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;

import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

public record LegacySimpleBlockConfiguration(BlockStateProvider toPlace) implements LegacyFeatureConfiguration {
    public static final Codec<LegacySimpleBlockConfiguration> CODEC = BlockStateProvider.DIRECT_CODEC.fieldOf("to_place")
            .xmap(LegacySimpleBlockConfiguration::new, LegacySimpleBlockConfiguration::toPlace).codec();
}

package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;

import net.minecraft.world.level.block.state.BlockState;

public class LegacyBlockStateConfiguration implements LegacyFeatureConfiguration {
    public static final Codec<LegacyBlockStateConfiguration> CODEC = BlockState.CODEC.fieldOf("state")
            .xmap(LegacyBlockStateConfiguration::new, config -> config.state).codec();

    public final BlockState state;

    public LegacyBlockStateConfiguration(final BlockState state) {
        this.state = state;
    }
}

package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

public class LegacyNoneFeatureConfiguration implements LegacyFeatureConfiguration {
    public static final LegacyNoneFeatureConfiguration INSTANCE = new LegacyNoneFeatureConfiguration();

    public static final Codec<LegacyNoneFeatureConfiguration> CODEC = MapCodec.unit(INSTANCE).codec();

    public LegacyNoneFeatureConfiguration() {
    }
}

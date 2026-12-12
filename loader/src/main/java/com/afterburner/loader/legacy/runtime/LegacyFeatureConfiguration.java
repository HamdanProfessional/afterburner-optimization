package com.afterburner.loader.legacy.runtime;

import java.util.stream.Stream;

import net.minecraft.world.level.levelgen.feature.Feature;

public interface LegacyFeatureConfiguration {
    LegacyNoneFeatureConfiguration NONE = LegacyNoneFeatureConfiguration.INSTANCE;

    default Stream<Feature> getFeatures() {
        return Stream.empty();
    }
}

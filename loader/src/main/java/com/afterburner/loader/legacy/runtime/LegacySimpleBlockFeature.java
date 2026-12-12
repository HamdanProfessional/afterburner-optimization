package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;

public final class LegacySimpleBlockFeature extends LegacyFeature<LegacySimpleBlockConfiguration> {
    static final LegacySimpleBlockFeature INSTANCE = new LegacySimpleBlockFeature();

    private LegacySimpleBlockFeature() {
        super(LegacySimpleBlockConfiguration.CODEC);
    }

    static Feature configured(final LegacySimpleBlockConfiguration config) {
        return new SimpleBlockFeature(config.toPlace());
    }

    @Override
    public boolean place(final LegacyFeaturePlaceContext<LegacySimpleBlockConfiguration> context) {
        return configured(context.config()).place(context.level(), context.chunkGenerator(), context.random(), context.origin());
    }
}

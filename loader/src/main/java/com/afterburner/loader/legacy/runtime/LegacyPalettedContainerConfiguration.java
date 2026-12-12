package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.world.level.chunk.Configuration;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.Strategy;

public final class LegacyPalettedContainerConfiguration implements Configuration {
    private final Palette.Factory factory;
    private final int bits;

    public LegacyPalettedContainerConfiguration(final Palette.Factory factory, final int bits) {
        this.factory = factory;
        this.bits = bits;
    }

    public Palette.Factory factory() {
        return factory;
    }

    public int bits() {
        return bits;
    }

    @Override
    public boolean alwaysRepack() {
        return false;
    }

    @Override
    public int bitsInMemory() {
        return bits;
    }

    @Override
    public int bitsInStorage() {
        return bits;
    }

    @Override
    public <T> Palette<T> createPalette(final Strategy<T> strategy, final List<T> values) {
        return factory.create(bits, values);
    }
}

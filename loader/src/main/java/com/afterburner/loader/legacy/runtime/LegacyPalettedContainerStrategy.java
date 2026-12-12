package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.SingleValuePalette;

public class LegacyPalettedContainerStrategy {
    public static final Palette.Factory SINGLE_VALUE_PALETTE_FACTORY = SingleValuePalette::create;
    public static final Palette.Factory LINEAR_PALETTE_FACTORY = LinearPalette::create;
    public static final Palette.Factory HASHMAP_PALETTE_FACTORY = HashMapPalette::create;

    public static final LegacyPalettedContainerStrategy SECTION_STATES = new LegacyPalettedContainerStrategy(4);
    public static final LegacyPalettedContainerStrategy SECTION_BIOMES = new LegacyPalettedContainerStrategy(2);

    private final int sizeBits;

    public LegacyPalettedContainerStrategy(final int sizeBits) {
        this.sizeBits = sizeBits;
    }

    public int size() {
        return 1 << (sizeBits * 3);
    }

    public int getIndex(final int x, final int y, final int z) {
        return (y << (sizeBits * 2)) | (z << sizeBits) | x;
    }

    public <A> LegacyPalettedContainerConfiguration getConfiguration(final IdMap<A> map, final int bits) {
        return null;
    }

    public int sizeBits() {
        return sizeBits;
    }
}

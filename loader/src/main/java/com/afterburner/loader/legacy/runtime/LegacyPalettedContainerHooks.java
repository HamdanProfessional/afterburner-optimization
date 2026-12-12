package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;

import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;

public final class LegacyPalettedContainerHooks {
    private LegacyPalettedContainerHooks() {
    }

    public static <T> PalettedContainer<T> newContainer(final IdMap<T> map, final T defaultValue,
            final LegacyPalettedContainerStrategy strategy) {
        return new PalettedContainer<>(defaultValue, modern(map, strategy));
    }

    public static <T> Codec<PalettedContainer<T>> codecRW(final IdMap<T> map, final Codec<T> codec,
            final LegacyPalettedContainerStrategy strategy, final T defaultValue) {
        return PalettedContainer.codecRW(codec, modern(map, strategy), defaultValue);
    }

    public static <T> Codec<PalettedContainerRO<T>> codecRO(final IdMap<T> map, final Codec<T> codec,
            final LegacyPalettedContainerStrategy strategy, final T defaultValue) {
        return PalettedContainer.codecRO(codec, modern(map, strategy), defaultValue);
    }

    private static <T> Strategy<T> modern(final IdMap<T> map, final LegacyPalettedContainerStrategy strategy) {
        return strategy != null && strategy.size() == 64 ? Strategy.createForBiomes(map) : Strategy.createForBlockStates(map);
    }
}

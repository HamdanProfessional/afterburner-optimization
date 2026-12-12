package com.afterburner.loader.legacy.runtime;

import java.util.function.BiFunction;
import java.util.function.Supplier;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

public record LegacySavedDataFactory<T extends SavedData>(Supplier<T> constructor,
        BiFunction<CompoundTag, HolderLookup.Provider, T> deserializer, DataFixTypes type) {
    public LegacySavedDataFactory(final Supplier<T> constructor,
            final BiFunction<CompoundTag, HolderLookup.Provider, T> deserializer) {
        this(constructor, deserializer, null);
    }
}

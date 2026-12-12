package com.afterburner.loader.legacy.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;

public record LegacyLootPoolEntryType(MapCodec<? extends LootPoolEntryContainer> codec) {
    private static final Map<MapCodec<?>, LegacyLootPoolEntryType> BY_CODEC = new ConcurrentHashMap<>();

    public LegacyLootPoolEntryType {
        if (codec != null) {
            BY_CODEC.putIfAbsent(codec, this);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static LegacyLootPoolEntryType of(final MapCodec<? extends LootPoolEntryContainer> codec) {
        final LegacyLootPoolEntryType known = BY_CODEC.get(codec);
        if (known != null) {
            return known;
        }
        new LegacyLootPoolEntryType(codec);
        return BY_CODEC.get(codec);
    }
}

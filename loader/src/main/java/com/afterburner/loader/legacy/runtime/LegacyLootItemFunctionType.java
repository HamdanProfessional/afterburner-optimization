package com.afterburner.loader.legacy.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

public record LegacyLootItemFunctionType<T extends LootItemFunction>(MapCodec<T> codec) {
    private static final Map<MapCodec<?>, LegacyLootItemFunctionType<?>> BY_CODEC = new ConcurrentHashMap<>();

    public LegacyLootItemFunctionType {
        if (codec != null) {
            BY_CODEC.putIfAbsent(codec, this);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static LegacyLootItemFunctionType<?> of(final MapCodec<? extends LootItemFunction> codec) {
        final LegacyLootItemFunctionType<?> known = BY_CODEC.get(codec);
        if (known != null) {
            return known;
        }
        new LegacyLootItemFunctionType<>((MapCodec) codec);
        return BY_CODEC.get(codec);
    }
}

package com.afterburner.loader.legacy.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public record LegacyLootItemConditionType(MapCodec<? extends LootItemCondition> codec) {
    private static final Map<MapCodec<?>, LegacyLootItemConditionType> BY_CODEC = new ConcurrentHashMap<>();

    public LegacyLootItemConditionType {
        if (codec != null) {
            BY_CODEC.putIfAbsent(codec, this);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static LegacyLootItemConditionType of(final MapCodec<? extends LootItemCondition> codec) {
        final LegacyLootItemConditionType known = BY_CODEC.get(codec);
        if (known != null) {
            return known;
        }
        new LegacyLootItemConditionType(codec);
        return BY_CODEC.get(codec);
    }
}

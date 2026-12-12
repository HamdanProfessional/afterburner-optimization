package com.afterburner.loader.legacy.runtime;

import java.util.Map;

import com.google.common.collect.MapMaker;

import net.minecraft.util.random.Weighted;
import net.minecraft.world.level.biome.MobSpawnSettings;

public final class LegacySpawnWeights {
    private static final Map<MobSpawnSettings.SpawnerData, Integer> WEIGHTS = new MapMaker().weakKeys().makeMap();

    private LegacySpawnWeights() {
    }

    public static MobSpawnSettings.SpawnerData record(final MobSpawnSettings.SpawnerData data, final int weight) {
        if (data != null) {
            WEIGHTS.put(data, Math.max(0, weight));
        }
        return data;
    }

    public static int weight(final MobSpawnSettings.SpawnerData data) {
        final Integer weight = data == null ? null : WEIGHTS.get(data);
        return weight == null ? 1 : weight;
    }

    public static Weighted<MobSpawnSettings.SpawnerData> weighted(final MobSpawnSettings.SpawnerData data) {
        return new Weighted<>(data, weight(data));
    }
}

package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

public class LegacyWeight {
    public static final Codec<LegacyWeight> CODEC = Codec.INT.flatXmap(value -> value < 0
            ? DataResult.error(() -> "Weight should be >= 0: " + value)
            : DataResult.success(of(value)), weight -> DataResult.success(weight.asInt()));
    private static final LegacyWeight ONE = new LegacyWeight(1);

    private final int value;

    protected LegacyWeight(final int value) {
        this.value = value;
    }

    public static LegacyWeight of(final int value) {
        if (value < 0) {
            throw new IllegalArgumentException("Weight should be >= 0");
        }
        return value == 1 ? ONE : new LegacyWeight(value);
    }

    public int asInt() {
        return value;
    }

    @Override
    public String toString() {
        return Integer.toString(value);
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(value);
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof LegacyWeight weight && weight.value == value;
    }
}

package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

public record LegacyKeyDispatchDataCodec<A>(MapCodec<A> codec) {
    public static <A> LegacyKeyDispatchDataCodec<A> of(final MapCodec<A> codec) {
        return new LegacyKeyDispatchDataCodec<>(codec);
    }
}

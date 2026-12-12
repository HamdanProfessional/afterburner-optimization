package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.valueproviders.IntProvider;

public final class LegacyIntProviderTypes {
    private LegacyIntProviderTypes() {
    }

    public static <P extends IntProvider> LegacyIntProviderType<P> register(final String name, final MapCodec<P> codec) {
        Registry.register(BuiltInRegistries.INT_PROVIDER_TYPE, name, codec);
        return new LegacyIntProviderType.Fixed<>(codec);
    }
}

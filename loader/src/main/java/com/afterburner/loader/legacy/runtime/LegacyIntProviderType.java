package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.util.valueproviders.BiasedToBottomInt;
import net.minecraft.util.valueproviders.ClampedInt;
import net.minecraft.util.valueproviders.ClampedNormalInt;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.util.valueproviders.WeightedListInt;

public interface LegacyIntProviderType<P extends IntProvider> {
    MapCodec<P> codec();

    LegacyIntProviderType<ConstantInt> CONSTANT = fixed(ConstantInt.MAP_CODEC);
    LegacyIntProviderType<UniformInt> UNIFORM = fixed(UniformInt.MAP_CODEC);
    LegacyIntProviderType<BiasedToBottomInt> BIASED_TO_BOTTOM = fixed(BiasedToBottomInt.MAP_CODEC);
    LegacyIntProviderType<ClampedInt> CLAMPED = fixed(ClampedInt.MAP_CODEC);
    LegacyIntProviderType<WeightedListInt> WEIGHTED_LIST = fixed(WeightedListInt.MAP_CODEC);
    LegacyIntProviderType<ClampedNormalInt> CLAMPED_NORMAL = fixed(ClampedNormalInt.MAP_CODEC);

    static <P extends IntProvider> LegacyIntProviderType<P> fixed(final MapCodec<P> codec) {
        return new Fixed<>(codec);
    }

    static <P extends IntProvider> LegacyIntProviderType<P> register(final String name, final MapCodec<P> codec) {
        return LegacyIntProviderTypes.register(name, codec);
    }

    record Fixed<P extends IntProvider>(MapCodec<P> codec) implements LegacyIntProviderType<P> {
    }
}

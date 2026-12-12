package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.valueproviders.IntProvider;

public abstract class LegacyIntProvider implements IntProvider {
    public LegacyIntProvider() {
    }

    public abstract LegacyIntProviderType<?> getType();

    @Override
    public MapCodec<? extends IntProvider> codec() {
        final LegacyIntProviderType<?> type = getType();
        return type == null ? MapCodec.unit(this) : type.codec();
    }
}

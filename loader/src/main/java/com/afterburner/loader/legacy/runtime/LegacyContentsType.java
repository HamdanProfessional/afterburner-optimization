package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.util.StringRepresentable;

public record LegacyContentsType<T extends ComponentContents>(MapCodec<T> codec, String id) implements StringRepresentable {
    @Override
    public String getSerializedName() {
        return id;
    }
}

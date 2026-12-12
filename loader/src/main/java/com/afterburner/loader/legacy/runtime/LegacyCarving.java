package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.BiomeGenerationSettings;

public enum LegacyCarving implements StringRepresentable {
    AIR("air"),
    LIQUID("liquid");

    public static final Codec<LegacyCarving> CODEC = StringRepresentable.fromEnum(LegacyCarving::values);

    private final String name;

    LegacyCarving(final String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public static Iterable<Holder<?>> carvers(final BiomeGenerationSettings settings, final LegacyCarving step) {
        if (step != AIR) {
            return List.of();
        }
        final List<Holder<?>> all = new ArrayList<>();
        settings.getCarvers().forEach(all::add);
        return all;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static BiomeGenerationSettings.Builder addCarver(final BiomeGenerationSettings.Builder builder, final LegacyCarving step,
            final ResourceKey key) {
        return builder.addCarver(key);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static BiomeGenerationSettings.PlainBuilder addCarver(final BiomeGenerationSettings.PlainBuilder builder, final LegacyCarving step,
            final Holder holder) {
        return builder.addCarver(holder);
    }
}

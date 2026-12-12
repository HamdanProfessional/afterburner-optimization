package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;

public final class LegacyStructureProcessorTypes {
    private LegacyStructureProcessorTypes() {
    }

    public static <P extends StructureProcessor> LegacyStructureProcessorType<P> register(final String name,
            final MapCodec<P> codec) {
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, name, codec);
        return new Registered<>(codec);
    }

    private record Registered<P extends StructureProcessor>(MapCodec<P> codec)
            implements LegacyStructureProcessorType<P> {
    }
}

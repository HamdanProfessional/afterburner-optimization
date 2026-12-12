package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

public interface LegacyStructureProcessorType<P extends StructureProcessor> {
    MapCodec<P> codec();

    Codec<StructureProcessor> SINGLE_CODEC = StructureProcessorType.SINGLE_CODEC;
    Codec<StructureProcessorList> LIST_OBJECT_CODEC = StructureProcessorType.LIST_OBJECT_CODEC;
    Codec<StructureProcessorList> DIRECT_CODEC = StructureProcessorType.DIRECT_CODEC;
    Codec<Holder<StructureProcessorList>> LIST_CODEC = StructureProcessorType.LIST_CODEC;

    static <P extends StructureProcessor> LegacyStructureProcessorType<P> register(final String name,
            final MapCodec<P> codec) {
        return LegacyStructureProcessorTypes.register(name, codec);
    }
}

package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public abstract class LegacyStructureProcessor implements StructureProcessor {
    @Override
    public MapCodec<? extends StructureProcessor> codec() {
        final LegacyStructureProcessorType<?> type = getType();
        final MapCodec<? extends StructureProcessor> codec = type == null ? null : type.codec();
        return codec == null ? MapCodec.unit((StructureProcessor) null) : codec;
    }

    protected abstract LegacyStructureProcessorType<?> getType();

    public StructureTemplate.StructureBlockInfo processBlock(final LevelReader level, final BlockPos pos,
            final BlockPos pivot, final StructureTemplate.StructureBlockInfo originalBlockInfo,
            final StructureTemplate.StructureBlockInfo currentBlockInfo, final StructurePlaceSettings settings) {
        return currentBlockInfo;
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(final LevelReader level, final BlockPos pos,
            final BlockPos pivot, final BlockPos originalPos,
            final StructureTemplate.StructureBlockInfo currentBlockInfo, final StructurePlaceSettings settings) {
        return processBlock(level, pos, pivot, currentBlockInfo, currentBlockInfo, settings);
    }
}

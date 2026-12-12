package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class LegacyMossBlock extends Block implements BonemealableBlock {
    public LegacyMossBlock(final BlockBehaviour.Properties properties) {
        super(properties);
    }

    public boolean isValidBonemealTarget(final LevelReader level, final BlockPos pos, final BlockState state) {
        return false;
    }

    public boolean isBonemealSuccess(final Level level, final RandomSource random, final BlockPos pos, final BlockState state) {
        return false;
    }

    public void performBonemeal(final ServerLevel level, final RandomSource random, final BlockPos pos, final BlockState state) {
    }

    @Override
    public boolean isValidBonemealTarget(final LevelReader level, final BlockPos pos, final BlockState state,
            final BonemealSource source) {
        return isValidBonemealTarget(level, pos, state);
    }

    @Override
    public boolean isBonemealSuccess(final Level level, final RandomSource random, final BlockPos pos,
            final BlockState state, final BonemealSource source) {
        return isBonemealSuccess(level, random, pos, state);
    }

    @Override
    public void performBonemeal(final ServerLevel level, final RandomSource random, final BlockPos pos,
            final BlockState state, final BonemealSource source) {
        performBonemeal(level, random, pos, state);
    }
}

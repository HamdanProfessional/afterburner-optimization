package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

public abstract class LegacyBlockStateProvider implements BlockStateProvider {
    protected abstract LegacyBlockStateProviderType<?> type();

    public abstract BlockState getState(RandomSource random, BlockPos pos);

    @Override
    public final BlockState getState(final LevelAccessor level, final RandomSource random, final BlockPos pos) {
        if (!(level instanceof WorldGenLevel worldGen)) {
            return getState(random, pos);
        }
        final WorldGenLevel previous = LegacyWorldgenHooks.enterLevel(worldGen);
        try {
            return getState(random, pos);
        } finally {
            LegacyWorldgenHooks.exitLevel(previous);
        }
    }

    @Override
    public MapCodec<? extends BlockStateProvider> codec() {
        return type().codec();
    }
}

package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface LegacyBlockColor {
    int getColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex);
}

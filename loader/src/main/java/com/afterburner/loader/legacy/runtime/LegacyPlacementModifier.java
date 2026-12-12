package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

public abstract class LegacyPlacementModifier implements PlacementModifier {
    public abstract Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos);

    public abstract LegacyPlacementModifierType<?> type();

    @Override
    public void modify(final PlacementContext context, final RandomSource random, final BlockPos pos,
            final Consumer<BlockPos> consumer) {
        getPositions(context, random, pos).forEach(consumer);
    }

    @Override
    public MapCodec<? extends PlacementModifier> codec() {
        return type().codec();
    }
}

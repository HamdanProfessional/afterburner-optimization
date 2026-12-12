package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;

public abstract class LegacyPlacementFilter extends LegacyPlacementModifier implements PlacementFilter {
    @Override
    public final Stream<BlockPos> getPositions(final PlacementContext context, final RandomSource random, final BlockPos pos) {
        return shouldPlace(context, random, pos) ? Stream.of(pos) : Stream.empty();
    }

    @Override
    public void modify(final PlacementContext context, final RandomSource random, final BlockPos pos,
            final Consumer<BlockPos> consumer) {
        if (shouldPlace(context, random, pos)) {
            consumer.accept(pos);
        }
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public MapCodec<? extends PlacementFilter> codec() {
        return (MapCodec) super.codec();
    }
}

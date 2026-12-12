package com.afterburner.loader.api.content;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

public final class FluidBehaviors {
    public EntityInside onEntityInside;
    public RandomTick onRandomTick;

    public FluidBehaviors() {}

    @FunctionalInterface
    public interface EntityInside {
        void inside(Level level, BlockPos pos, FluidState state, Entity entity);
    }

    @FunctionalInterface
    public interface RandomTick {
        void tick(ServerLevel level, BlockPos pos, FluidState state, RandomSource random);
    }
}

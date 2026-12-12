package com.afterburner.loader.content.fluid;

import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import com.afterburner.loader.api.content.FluidBehaviors;
import com.afterburner.loader.content.FluidSlot;
import com.afterburner.loader.content.HotCalls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.fluids.ForgeFlowingFluid;

public final class SlotFluid {
    private SlotFluid() {}

    static void randomTick(final FluidSlot slot, final ServerLevel level, final BlockPos pos, final FluidState state,
                           final RandomSource random) {
        final FluidBehaviors.RandomTick callback = slot.behaviors().onRandomTick;
        if (callback != null) {
            try {
                callback.tick(level, pos, state, random);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onRandomTick", t);
            }
        }
    }

    public static final class Source extends ForgeFlowingFluid.Source {
        private final FluidSlot slot;

        public Source(final FluidSlot slot, final Properties properties) {
            super(properties);
            this.slot = slot;
        }

        @Override
        public Item getBucket() {
            return slot.isBound() && slot.spec().hasBucket ? super.getBucket() : Items.AIR;
        }

        @Override
        public int getTickDelay(final LevelReader level) {
            return Math.max(1, slot.spec().tickDelay);
        }

        @Override
        protected int getSlopeFindDistance(final LevelReader level) {
            return slot.spec().slopeFindDistance;
        }

        @Override
        protected int getDropOff(final LevelReader level) {
            return slot.spec().levelDecreasePerBlock;
        }

        @Override
        protected float getExplosionResistance() {
            return slot.spec().explosionResistance;
        }

        @Override
        protected boolean isRandomlyTicking() {
            return slot.behaviors().onRandomTick != null;
        }

        @Override
        protected void randomTick(final ServerLevel level, final BlockPos pos, final FluidState fluidState,
                                  final RandomSource random) {
            SlotFluid.randomTick(slot, level, pos, fluidState, random);
        }
    }

    public static final class Flowing extends ForgeFlowingFluid.Flowing {
        private final FluidSlot slot;

        public Flowing(final FluidSlot slot, final Properties properties) {
            super(properties);
            this.slot = slot;
        }

        @Override
        public Item getBucket() {
            return slot.isBound() && slot.spec().hasBucket ? super.getBucket() : Items.AIR;
        }

        @Override
        public int getTickDelay(final LevelReader level) {
            return Math.max(1, slot.spec().tickDelay);
        }

        @Override
        protected int getSlopeFindDistance(final LevelReader level) {
            return slot.spec().slopeFindDistance;
        }

        @Override
        protected int getDropOff(final LevelReader level) {
            return slot.spec().levelDecreasePerBlock;
        }

        @Override
        protected float getExplosionResistance() {
            return slot.spec().explosionResistance;
        }

        @Override
        protected boolean isRandomlyTicking() {
            return slot.behaviors().onRandomTick != null;
        }

        @Override
        protected void randomTick(final ServerLevel level, final BlockPos pos, final FluidState fluidState,
                                  final RandomSource random) {
            SlotFluid.randomTick(slot, level, pos, fluidState, random);
        }
    }
}

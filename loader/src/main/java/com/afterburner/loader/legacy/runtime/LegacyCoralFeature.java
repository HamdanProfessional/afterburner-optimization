package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseCoralWallFanBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;

public abstract class LegacyCoralFeature extends LegacyFeature<LegacyNoneFeatureConfiguration> {
    public LegacyCoralFeature(final Codec<LegacyNoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(final LegacyFeaturePlaceContext<LegacyNoneFeatureConfiguration> context) {
        final RandomSource random = context.random();
        final Optional<Block> block = BuiltInRegistries.BLOCK.getRandomElementOf(BlockTags.CORAL_BLOCKS, random).map(Holder::value);
        return block.isPresent() && placeFeature(context.level(), random, context.origin(), block.get().defaultBlockState());
    }

    protected abstract boolean placeFeature(LevelAccessor level, RandomSource random, BlockPos pos, BlockState state);

    protected boolean placeCoralBlock(final LevelAccessor level, final RandomSource random, final BlockPos pos, final BlockState state) {
        final BlockPos above = pos.above();
        final BlockState current = level.getBlockState(pos);
        if (!(current.is(Blocks.WATER) || current.is(BlockTags.CORALS)) || !level.getBlockState(above).is(Blocks.WATER)) {
            return false;
        }
        level.setBlock(pos, state, 3);
        if (random.nextFloat() < 0.25F) {
            BuiltInRegistries.BLOCK.getRandomElementOf(BlockTags.CORALS, random).map(Holder::value)
                    .ifPresent(coral -> level.setBlock(above, coral.defaultBlockState(), 2));
        } else if (random.nextFloat() < 0.05F) {
            level.setBlock(above, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, random.nextInt(4) + 1), 2);
        }
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            if (random.nextFloat() < 0.2F) {
                final BlockPos side = pos.relative(direction);
                if (level.getBlockState(side).is(Blocks.WATER)) {
                    BuiltInRegistries.BLOCK.getRandomElementOf(BlockTags.WALL_CORALS, random).map(Holder::value).ifPresent(fan -> {
                        BlockState fanState = fan.defaultBlockState();
                        if (fanState.hasProperty(BaseCoralWallFanBlock.FACING)) {
                            fanState = fanState.setValue(BaseCoralWallFanBlock.FACING, direction);
                        }
                        level.setBlock(side, fanState, 2);
                    });
                }
            }
        }
        return true;
    }

    public static class Mushroom extends LegacyCoralFeature {
        public Mushroom(final Codec<LegacyNoneFeatureConfiguration> codec) {
            super(codec);
        }

        @Override
        protected boolean placeFeature(final LevelAccessor level, final RandomSource random, final BlockPos pos, final BlockState state) {
            final int height = random.nextInt(3) + 3;
            final int width = random.nextInt(3) + 3;
            final int depth = random.nextInt(3) + 3;
            final int sink = random.nextInt(3) + 1;
            final BlockPos.MutableBlockPos at = pos.mutable();
            for (int x = 0; x <= width; x++) {
                for (int y = 0; y <= height; y++) {
                    for (int z = 0; z <= depth; z++) {
                        at.set(x + pos.getX(), y + pos.getY(), z + pos.getZ());
                        at.move(Direction.DOWN, sink);
                        if ((x != 0 && x != width || y != 0 && y != height)
                                && (z != 0 && z != depth || y != 0 && y != height)
                                && (x != 0 && x != width || z != 0 && z != depth)
                                && (x == 0 || x == width || y == 0 || y == height || z == 0 || z == depth)
                                && !(random.nextFloat() < 0.1F)) {
                            placeCoralBlock(level, random, at, state);
                        }
                    }
                }
            }
            return true;
        }
    }

    public static class Tree extends LegacyCoralFeature {
        public Tree(final Codec<LegacyNoneFeatureConfiguration> codec) {
            super(codec);
        }

        @Override
        protected boolean placeFeature(final LevelAccessor level, final RandomSource random, final BlockPos pos, final BlockState state) {
            final BlockPos.MutableBlockPos at = pos.mutable();
            final int stem = random.nextInt(3) + 1;
            for (int i = 0; i < stem; i++) {
                if (!placeCoralBlock(level, random, at, state)) {
                    return true;
                }
                at.move(Direction.UP);
            }
            final BlockPos top = at.immutable();
            final int branches = random.nextInt(3) + 2;
            final List<Direction> directions = Direction.Plane.HORIZONTAL.shuffledCopy(random);
            for (final Direction direction : directions.subList(0, branches)) {
                at.set(top);
                at.move(direction);
                final int length = random.nextInt(5) + 2;
                int sinceTurn = 0;
                for (int i = 0; i < length && placeCoralBlock(level, random, at, state); i++) {
                    sinceTurn++;
                    at.move(Direction.UP);
                    if (i == 0 || sinceTurn >= 2 && random.nextFloat() < 0.25F) {
                        at.move(direction);
                        sinceTurn = 0;
                    }
                }
            }
            return true;
        }
    }

    public static class Claw extends LegacyCoralFeature {
        public Claw(final Codec<LegacyNoneFeatureConfiguration> codec) {
            super(codec);
        }

        @Override
        protected boolean placeFeature(final LevelAccessor level, final RandomSource random, final BlockPos pos, final BlockState state) {
            if (!placeCoralBlock(level, random, pos, state)) {
                return false;
            }
            final Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            final int arms = random.nextInt(2) + 2;
            final List<Direction> sides = Util.toShuffledList(Stream.of(facing, facing.getClockWise(), facing.getCounterClockWise()), random);
            for (final Direction side : sides.subList(0, arms)) {
                final BlockPos.MutableBlockPos at = pos.mutable();
                final int base = random.nextInt(2) + 1;
                at.move(side);
                final Direction grow;
                final int length;
                if (side == facing) {
                    grow = facing;
                    length = random.nextInt(3) + 2;
                } else {
                    at.move(Direction.UP);
                    grow = Util.getRandom(new Direction[]{side, Direction.UP}, random);
                    length = random.nextInt(3) + 3;
                }
                for (int i = 0; i < base && placeCoralBlock(level, random, at, state); i++) {
                    at.move(grow);
                }
                at.move(grow.getOpposite());
                at.move(Direction.UP);
                for (int i = 0; i < length; i++) {
                    at.move(facing);
                    if (!placeCoralBlock(level, random, at, state)) {
                        break;
                    }
                    if (random.nextFloat() < 0.25F) {
                        at.move(Direction.UP);
                    }
                }
            }
            return true;
        }
    }
}

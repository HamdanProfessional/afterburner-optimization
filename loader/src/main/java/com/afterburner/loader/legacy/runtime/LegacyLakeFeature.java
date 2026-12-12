package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

public class LegacyLakeFeature extends LegacyFeature<LegacyLakeFeature.Configuration> {
    private static final BlockState AIR = Blocks.CAVE_AIR.defaultBlockState();

    public LegacyLakeFeature(final Codec<Configuration> codec) {
        super(codec);
    }

    private static boolean filled(final boolean[] grid, final int x, final int y, final int z) {
        return grid[(x * 16 + z) * 8 + y];
    }

    private static boolean edge(final boolean[] grid, final int x, final int y, final int z) {
        return !filled(grid, x, y, z) && (x < 15 && filled(grid, x + 1, y, z) || x > 0 && filled(grid, x - 1, y, z)
                || z < 15 && filled(grid, x, y, z + 1) || z > 0 && filled(grid, x, y, z - 1)
                || y < 7 && filled(grid, x, y + 1, z) || y > 0 && filled(grid, x, y - 1, z));
    }

    @Override
    public boolean place(final LegacyFeaturePlaceContext<Configuration> context) {
        BlockPos origin = context.origin();
        final WorldGenLevel level = context.level();
        final RandomSource random = context.random();
        final Configuration config = context.config();
        if (origin.getY() <= level.getMinY() + 4) {
            return false;
        }
        origin = origin.below(4);
        final boolean[] grid = new boolean[2048];
        final int blobs = random.nextInt(4) + 4;
        for (int i = 0; i < blobs; i++) {
            final double sizeX = random.nextDouble() * 6.0 + 3.0;
            final double sizeY = random.nextDouble() * 4.0 + 2.0;
            final double sizeZ = random.nextDouble() * 6.0 + 3.0;
            final double centerX = random.nextDouble() * (16.0 - sizeX - 2.0) + 1.0 + sizeX / 2.0;
            final double centerY = random.nextDouble() * (8.0 - sizeY - 4.0) + 2.0 + sizeY / 2.0;
            final double centerZ = random.nextDouble() * (16.0 - sizeZ - 2.0) + 1.0 + sizeZ / 2.0;
            for (int x = 1; x < 15; x++) {
                for (int z = 1; z < 15; z++) {
                    for (int y = 1; y < 7; y++) {
                        final double dx = (x - centerX) / (sizeX / 2.0);
                        final double dy = (y - centerY) / (sizeY / 2.0);
                        final double dz = (z - centerZ) / (sizeZ / 2.0);
                        if (dx * dx + dy * dy + dz * dz < 1.0) {
                            grid[(x * 16 + z) * 8 + y] = true;
                        }
                    }
                }
            }
        }
        final BlockState fluid = LegacyWorldgenHooks.getState(config.fluid(), random, origin);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 8; y++) {
                    if (edge(grid, x, y, z)) {
                        final BlockState state = level.getBlockState(origin.offset(x, y, z));
                        if (y >= 4 && state.liquid()) {
                            return false;
                        }
                        if (y < 4 && !state.isSolid() && level.getBlockState(origin.offset(x, y, z)) != fluid) {
                            return false;
                        }
                    }
                }
            }
        }
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 8; y++) {
                    if (filled(grid, x, y, z)) {
                        final BlockPos pos = origin.offset(x, y, z);
                        if (canReplaceBlock(level.getBlockState(pos))) {
                            final boolean above = y >= 4;
                            level.setBlock(pos, above ? AIR : fluid, 2);
                            if (above) {
                                level.scheduleTick(pos, AIR.getBlock(), 0);
                                markAboveForPostProcessing(level, pos);
                            }
                        }
                    }
                }
            }
        }
        final BlockState barrier = LegacyWorldgenHooks.getState(config.barrier(), random, origin);
        if (!barrier.isAir()) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = 0; y < 8; y++) {
                        if (edge(grid, x, y, z) && (y < 4 || random.nextInt(2) != 0)) {
                            final BlockState state = level.getBlockState(origin.offset(x, y, z));
                            if (state.isSolid() && !state.is(BlockTags.LAVA_POOL_STONE_CANNOT_REPLACE)) {
                                final BlockPos pos = origin.offset(x, y, z);
                                level.setBlock(pos, barrier, 2);
                                markAboveForPostProcessing(level, pos);
                            }
                        }
                    }
                }
            }
        }
        if (fluid.getFluidState().is(FluidTags.WATER)) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    final BlockPos pos = origin.offset(x, 4, z);
                    if (level.getBiome(pos).value().shouldFreeze(level, pos, false) && canReplaceBlock(level.getBlockState(pos))) {
                        level.setBlock(pos, Blocks.ICE.defaultBlockState(), 2);
                    }
                }
            }
        }
        return true;
    }

    private boolean canReplaceBlock(final BlockState state) {
        return !state.is(BlockTags.FEATURES_CANNOT_REPLACE);
    }

    public record Configuration(BlockStateProvider fluid, BlockStateProvider barrier) implements LegacyFeatureConfiguration {
        public static final Codec<Configuration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockStateProvider.DIRECT_CODEC.fieldOf("fluid").forGetter(Configuration::fluid),
                BlockStateProvider.DIRECT_CODEC.fieldOf("barrier").forGetter(Configuration::barrier))
                .apply(instance, Configuration::new));
    }
}

package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.rootplacers.RootPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;

public final class LegacyTreeHooks {
    private LegacyTreeHooks() {
    }

    private static WorldGenLevel worldGen(final LevelSimulatedReader level) {
        return (WorldGenLevel) level;
    }

    public static List<FoliagePlacer.FoliageAttachment> placeTrunk(final TrunkPlacer placer, final LevelSimulatedReader level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final int height, final BlockPos pos,
            final LegacyTreeConfiguration config) {
        return placer.placeTrunk(worldGen(level), setter, random, height, pos, config.feature());
    }

    public static boolean isFree(final TrunkPlacer placer, final LevelSimulatedReader level, final BlockPos pos) {
        return placer.isFree(worldGen(level), pos);
    }

    public static boolean validTreePos(final TrunkPlacer placer, final LevelSimulatedReader level, final BlockPos pos) {
        return TreeFeature.validTreePos(level, pos);
    }

    public static boolean placeLog(final TrunkPlacer placer, final LevelSimulatedReader level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final BlockPos pos,
            final LegacyTreeConfiguration config) {
        return placeLog(placer, level, setter, random, pos, config, Function.identity());
    }

    public static boolean placeLog(final TrunkPlacer placer, final LevelSimulatedReader level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final BlockPos pos,
            final LegacyTreeConfiguration config, final Function<BlockState, BlockState> propertySetter) {
        if (!TreeFeature.validTreePos(level, pos)) {
            return false;
        }
        setter.accept(pos, propertySetter.apply(LegacyWorldgenHooks.getState(config.trunkProvider, random, pos)));
        return true;
    }

    public static void placeLogIfFree(final TrunkPlacer placer, final LevelSimulatedReader level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final BlockPos.MutableBlockPos pos,
            final LegacyTreeConfiguration config) {
        if (placer.isFree(worldGen(level), pos)) {
            placeLog(placer, level, setter, random, pos, config);
        }
    }

    public static void setDirtAt(final LevelSimulatedReader level, final BiConsumer<BlockPos, BlockState> setter,
            final RandomSource random, final BlockPos pos, final LegacyTreeConfiguration config) {
        if (config.forceDirt || !level.isStateAtPosition(pos, state -> state.is(BlockTags.DIRT) && !state.is(Blocks.GRASS_BLOCK)
                && !state.is(Blocks.MYCELIUM))) {
            setter.accept(pos, LegacyWorldgenHooks.getState(config.dirtProvider, random, pos));
        }
    }

    public static void createFoliage(final FoliagePlacer placer, final LevelSimulatedReader level,
            final FoliagePlacer.FoliageSetter setter, final RandomSource random, final LegacyTreeConfiguration config,
            final int height, final FoliagePlacer.FoliageAttachment attachment, final int foliageHeight, final int radius) {
        placer.createFoliage(worldGen(level), setter, random, config.feature(), height, attachment, foliageHeight, radius);
    }

    public static boolean tryPlaceLeaf(final LevelSimulatedReader level, final FoliagePlacer.FoliageSetter setter,
            final RandomSource random, final LegacyTreeConfiguration config, final BlockPos pos) {
        if (!TreeFeature.validTreePos(level, pos)) {
            return false;
        }
        BlockState state = LegacyWorldgenHooks.getState(config.foliageProvider, random, pos);
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED,
                    level.isFluidAtPosition(pos, fluid -> fluid.isSourceOfType(Fluids.WATER)));
        }
        setter.set(pos, state);
        return true;
    }

    public static int foliageHeight(final FoliagePlacer placer, final RandomSource random, final int height,
            final LegacyTreeConfiguration config) {
        return placer.foliageHeight(random, height, config.feature());
    }

    public static boolean placeRoots(final RootPlacer placer, final LevelSimulatedReader level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final BlockPos pos, final BlockPos trunkOrigin,
            final LegacyTreeConfiguration config) {
        return placer.placeRoots(worldGen(level), setter, random, pos, trunkOrigin, config.feature());
    }

    private static final int GROWER_WEIGHT = 1000;

    public static TreeGrower treeGrower(final String name, final Optional<ResourceKey<Feature>> megaTree,
            final Optional<ResourceKey<Feature>> tree, final Optional<ResourceKey<Feature>> flowers) {
        return treeGrower(name, 0.0F, megaTree, Optional.empty(), tree, Optional.empty(), flowers, Optional.empty());
    }

    public static TreeGrower treeGrower(final String name, final float secondaryChance, final Optional<ResourceKey<Feature>> megaTree,
            final Optional<ResourceKey<Feature>> secondaryMegaTree, final Optional<ResourceKey<Feature>> tree,
            final Optional<ResourceKey<Feature>> secondaryTree, final Optional<ResourceKey<Feature>> flowers,
            final Optional<ResourceKey<Feature>> secondaryFlowers) {
        final WeightedList<ResourceKey<Feature>> flowerTrees = flowers.isPresent() || secondaryFlowers.isPresent()
                ? weighted(flowers.or(() -> tree), secondaryFlowers.or(() -> secondaryTree), secondaryChance)
                : WeightedList.of();
        return new TreeGrower(name, weighted(tree, secondaryTree, secondaryChance),
                weighted(megaTree, secondaryMegaTree, secondaryChance), flowerTrees, tree.or(() -> megaTree).orElse(null));
    }

    private static WeightedList<ResourceKey<Feature>> weighted(final Optional<ResourceKey<Feature>> main,
            final Optional<ResourceKey<Feature>> secondary, final float secondaryChance) {
        final int secondaryWeight = secondary.isPresent()
                ? Math.max(0, Math.min(GROWER_WEIGHT, Math.round(secondaryChance * GROWER_WEIGHT))) : 0;
        final List<Weighted<ResourceKey<Feature>>> entries = new ArrayList<>(2);
        if (main.isPresent() && secondaryWeight < GROWER_WEIGHT) {
            entries.add(new Weighted<>(main.get(), GROWER_WEIGHT - secondaryWeight));
        }
        if (secondaryWeight > 0) {
            entries.add(new Weighted<>(secondary.get(), secondaryWeight));
        }
        return WeightedList.of(entries);
    }

    @SuppressWarnings("unchecked")
    private static <T> T invoke(final WorldGenLevel level, final MethodHandle old, final Object... args) {
        final WorldGenLevel previous = level != null ? LegacyWorldgenHooks.enterLevel(level) : null;
        try {
            return (T) old.invokeWithArguments(args);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        } finally {
            if (level != null) {
                LegacyWorldgenHooks.exitLevel(previous);
            }
        }
    }

    public static List<FoliagePlacer.FoliageAttachment> placeTrunkBridge(final TrunkPlacer self, final WorldGenLevel level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final int height, final BlockPos pos,
            final TreeFeature tree, final MethodHandle old) {
        return invoke(level, old, self, level, setter, random, height, pos, LegacyTreeConfiguration.of(tree));
    }

    public static int foliageHeightBridge(final FoliagePlacer self, final RandomSource random, final int height,
            final TreeFeature tree, final MethodHandle old) {
        return (Integer) invoke(null, old, self, random, height, LegacyTreeConfiguration.of(tree));
    }

    public static void createFoliageBridge(final FoliagePlacer self, final WorldGenLevel level,
            final FoliagePlacer.FoliageSetter setter, final RandomSource random, final TreeFeature tree, final int height,
            final FoliagePlacer.FoliageAttachment attachment, final int foliageHeight, final int radius, final int offset,
            final MethodHandle old) {
        invoke(level, old, self, level, setter, random, LegacyTreeConfiguration.of(tree), height, attachment, foliageHeight, radius, offset);
    }

    public static boolean placeRootsBridge(final RootPlacer self, final WorldGenLevel level,
            final BiConsumer<BlockPos, BlockState> setter, final RandomSource random, final BlockPos pos, final BlockPos trunkOrigin,
            final TreeFeature tree, final MethodHandle old) {
        return (Boolean) invoke(level, old, self, level, setter, random, pos, trunkOrigin, LegacyTreeConfiguration.of(tree));
    }

    private static final ThreadLocal<Object[]> SUPER_GROWER = new ThreadLocal<>();

    public static WeightedList<ResourceKey<Feature>> superGrowerTrees(final Optional<ResourceKey<Feature>> megaTree,
            final Optional<ResourceKey<Feature>> tree, final Optional<ResourceKey<Feature>> flowers) {
        SUPER_GROWER.set(new Object[] {weighted(megaTree, Optional.empty(), 0.0F),
                flowers.isPresent() ? weighted(flowers, Optional.empty(), 0.0F) : WeightedList.<ResourceKey<Feature>>of(),
                tree.or(() -> megaTree).orElse(null)});
        return weighted(tree, Optional.empty(), 0.0F);
    }

    @SuppressWarnings("unchecked")
    public static WeightedList<ResourceKey<Feature>> superGrowerMega() {
        return (WeightedList<ResourceKey<Feature>>) SUPER_GROWER.get()[0];
    }

    @SuppressWarnings("unchecked")
    public static WeightedList<ResourceKey<Feature>> superGrowerFlowers() {
        return (WeightedList<ResourceKey<Feature>>) SUPER_GROWER.get()[1];
    }

    @SuppressWarnings("unchecked")
    public static ResourceKey<Feature> superGrowerFallback() {
        final Object[] rest = SUPER_GROWER.get();
        SUPER_GROWER.remove();
        return (ResourceKey<Feature>) rest[2];
    }

    public static Optional<ResourceKey<Feature>> growerFirst(final WeightedList<ResourceKey<Feature>> list) {
        return list.unwrap().stream().findFirst().map(Weighted::value);
    }
}

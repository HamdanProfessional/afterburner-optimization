package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BiConsumer;

import com.google.common.collect.Iterables;
import com.google.common.collect.Sets;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;

public class LegacyTreeFeature extends LegacyFeature<LegacyTreeConfiguration> {
    private static final int BLOCK_UPDATE_FLAGS = 19;

    public LegacyTreeFeature(final Codec<LegacyTreeConfiguration> codec) {
        super(codec);
    }

    public static boolean isVine(final LevelSimulatedReader level, final BlockPos pos) {
        return TreeFeature.isVine(level, pos);
    }

    public static boolean isAirOrLeaves(final LevelSimulatedReader level, final BlockPos pos) {
        return TreeFeature.isAirOrLeaves(level, pos);
    }

    public static boolean validTreePos(final LevelSimulatedReader level, final BlockPos pos) {
        return TreeFeature.validTreePos(level, pos);
    }

    protected static void setBlockKnownShape(final LevelWriter level, final BlockPos pos, final BlockState state) {
        level.setBlock(pos, state, BLOCK_UPDATE_FLAGS);
    }

    protected boolean doPlace(final WorldGenLevel level, final RandomSource random, final BlockPos pos,
            final BiConsumer<BlockPos, BlockState> rootSetter, final BiConsumer<BlockPos, BlockState> trunkSetter,
            final FoliagePlacer.FoliageSetter foliageSetter, final LegacyTreeConfiguration config) {
        final TreeFeature tree = config.feature();
        final int height = config.trunkPlacer.getTreeHeight(random);
        final int foliageHeight = config.foliagePlacer.foliageHeight(random, height, tree);
        final int trunkLength = height - foliageHeight;
        final int foliageRadius = config.foliagePlacer.foliageRadius(random, trunkLength);
        final BlockPos trunkOrigin = config.rootPlacer.map(placer -> placer.getTrunkOrigin(pos, random)).orElse(pos);
        final int bottom = Math.min(pos.getY(), trunkOrigin.getY());
        final int top = Math.max(pos.getY(), trunkOrigin.getY()) + height + 1;
        if (bottom < level.getMinY() + 1 || top > level.getMaxY() + 1) {
            return false;
        }
        final OptionalInt minClipped = config.minimumSize.minClippedHeight();
        final int freeHeight = getMaxFreeTreeHeight(level, height, trunkOrigin, config);
        if (freeHeight < height && (minClipped.isEmpty() || freeHeight < minClipped.getAsInt())) {
            return false;
        }
        if (config.rootPlacer.isPresent() && !config.rootPlacer.get().placeRoots(level, rootSetter, random, pos, trunkOrigin, tree)) {
            return false;
        }
        final List<FoliagePlacer.FoliageAttachment> attachments = config.trunkPlacer.placeTrunk(level, trunkSetter, random,
                freeHeight, trunkOrigin, tree);
        attachments.forEach(attachment -> config.foliagePlacer.createFoliage(level, foliageSetter, random, tree, freeHeight,
                attachment, foliageHeight, foliageRadius));
        return true;
    }

    private int getMaxFreeTreeHeight(final WorldGenLevel level, final int trunkHeight, final BlockPos topPosition,
            final LegacyTreeConfiguration config) {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y <= trunkHeight + 1; y++) {
            final int size = config.minimumSize.getSizeAtHeight(trunkHeight, y);
            for (int x = -size; x <= size; x++) {
                for (int z = -size; z <= size; z++) {
                    pos.setWithOffset(topPosition, x, y, z);
                    if (!config.trunkPlacer.isFree(level, pos) || !config.ignoreVines && isVine(level, pos)) {
                        return y - 2;
                    }
                }
            }
        }
        return trunkHeight;
    }

    @Override
    protected void setBlock(final LevelWriter level, final BlockPos pos, final BlockState state) {
        setBlockKnownShape(level, pos, state);
    }

    @Override
    public final boolean place(final LegacyFeaturePlaceContext<LegacyTreeConfiguration> context) {
        final WorldGenLevel level = context.level();
        final RandomSource random = context.random();
        final BlockPos origin = context.origin();
        final LegacyTreeConfiguration config = context.config();
        final Set<BlockPos> roots = new HashSet<>();
        final Set<BlockPos> trunk = new HashSet<>();
        final Set<BlockPos> foliage = new HashSet<>();
        final Set<BlockPos> decorations = new HashSet<>();
        final BiConsumer<BlockPos, BlockState> rootSetter = (pos, state) -> {
            roots.add(pos.immutable());
            level.setBlock(pos, state, BLOCK_UPDATE_FLAGS);
        };
        final BiConsumer<BlockPos, BlockState> trunkSetter = (pos, state) -> {
            trunk.add(pos.immutable());
            level.setBlock(pos, state, BLOCK_UPDATE_FLAGS);
        };
        final FoliagePlacer.FoliageSetter foliageSetter = new FoliagePlacer.FoliageSetter() {
            @Override
            public void set(final BlockPos pos, final BlockState state) {
                foliage.add(pos.immutable());
                level.setBlock(pos, state, BLOCK_UPDATE_FLAGS);
            }

            @Override
            public boolean isSet(final BlockPos pos) {
                return foliage.contains(pos);
            }
        };
        final BiConsumer<BlockPos, BlockState> decorationSetter = (pos, state) -> {
            decorations.add(pos.immutable());
            level.setBlock(pos, state, BLOCK_UPDATE_FLAGS);
        };
        final LegacyTreeConfiguration previous = LegacyTreeConfiguration.PLACING.get();
        LegacyTreeConfiguration.PLACING.set(config);
        try {
            final boolean placed = doPlace(level, random, origin, rootSetter, trunkSetter, foliageSetter, config);
            if (!placed || trunk.isEmpty() && foliage.isEmpty()) {
                return false;
            }
            if (!config.decorators.isEmpty()) {
                final TreeDecorator.Context decoratorContext = new TreeDecorator.Context(level, decorationSetter, random, trunk,
                        foliage, roots);
                config.decorators.forEach(decorator -> decorator.place(decoratorContext));
            }
        } finally {
            LegacyTreeConfiguration.PLACING.set(previous);
        }
        return BoundingBox.encapsulatingPositions(Iterables.concat(roots, trunk, foliage, decorations)).map(box -> {
            final DiscreteVoxelShape shape = updateLeaves(level, box, trunk, decorations, roots);
            StructureTemplate.updateShapeAtEdge(level, 3, shape, box.minX(), box.minY(), box.minZ());
            return true;
        }).orElse(false);
    }

    private static DiscreteVoxelShape updateLeaves(final LevelAccessor level, final BoundingBox box, final Set<BlockPos> trunk,
            final Set<BlockPos> decorations, final Set<BlockPos> roots) {
        final DiscreteVoxelShape shape = new BitSetDiscreteVoxelShape(box.getXSpan(), box.getYSpan(), box.getZSpan());
        final List<Set<BlockPos>> byDistance = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            byDistance.add(new HashSet<>());
        }
        for (final BlockPos pos : new ArrayList<>(Sets.union(decorations, roots))) {
            if (box.isInside(pos)) {
                shape.fill(pos.getX() - box.minX(), pos.getY() - box.minY(), pos.getZ() - box.minZ());
            }
        }
        final BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
        int distance = 0;
        byDistance.get(0).addAll(trunk);
        while (true) {
            while (distance >= 7 || !byDistance.get(distance).isEmpty()) {
                if (distance >= 7) {
                    return shape;
                }
                final Iterator<BlockPos> iterator = byDistance.get(distance).iterator();
                final BlockPos pos = iterator.next();
                iterator.remove();
                if (!box.isInside(pos)) {
                    continue;
                }
                if (distance != 0) {
                    final BlockState state = level.getBlockState(pos);
                    setBlockKnownShape(level, pos, state.setValue(BlockStateProperties.DISTANCE, distance));
                }
                shape.fill(pos.getX() - box.minX(), pos.getY() - box.minY(), pos.getZ() - box.minZ());
                for (final Direction direction : Direction.values()) {
                    neighbour.setWithOffset(pos, direction);
                    if (!box.isInside(neighbour)) {
                        continue;
                    }
                    final int x = neighbour.getX() - box.minX();
                    final int y = neighbour.getY() - box.minY();
                    final int z = neighbour.getZ() - box.minZ();
                    if (shape.isFull(x, y, z)) {
                        continue;
                    }
                    final OptionalInt current = LeavesBlock.getOptionalDistanceAt(level.getBlockState(neighbour));
                    if (current.isPresent()) {
                        final int next = Math.min(current.getAsInt(), distance + 1);
                        if (next < 7) {
                            byDistance.get(next).add(neighbour.immutable());
                            distance = Math.min(distance, next);
                        }
                    }
                }
            }
            distance++;
        }
    }
}

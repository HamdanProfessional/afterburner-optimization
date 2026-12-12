package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Map;

import com.google.common.collect.ImmutableMap;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedStateProvider;

public final class LegacyToolTables {
    private static final Map<Block, Block> STRIP = ImmutableMap.<Block, Block>builder()
            .put(Blocks.OAK_WOOD, Blocks.STRIPPED_OAK_WOOD).put(Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG)
            .put(Blocks.DARK_OAK_WOOD, Blocks.STRIPPED_DARK_OAK_WOOD).put(Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG)
            .put(Blocks.PALE_OAK_WOOD, Blocks.STRIPPED_PALE_OAK_WOOD).put(Blocks.PALE_OAK_LOG, Blocks.STRIPPED_PALE_OAK_LOG)
            .put(Blocks.ACACIA_WOOD, Blocks.STRIPPED_ACACIA_WOOD).put(Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG)
            .put(Blocks.CHERRY_WOOD, Blocks.STRIPPED_CHERRY_WOOD).put(Blocks.CHERRY_LOG, Blocks.STRIPPED_CHERRY_LOG)
            .put(Blocks.BIRCH_WOOD, Blocks.STRIPPED_BIRCH_WOOD).put(Blocks.BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG)
            .put(Blocks.JUNGLE_WOOD, Blocks.STRIPPED_JUNGLE_WOOD).put(Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG)
            .put(Blocks.SPRUCE_WOOD, Blocks.STRIPPED_SPRUCE_WOOD).put(Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG)
            .put(Blocks.WARPED_STEM, Blocks.STRIPPED_WARPED_STEM).put(Blocks.WARPED_HYPHAE, Blocks.STRIPPED_WARPED_HYPHAE)
            .put(Blocks.CRIMSON_STEM, Blocks.STRIPPED_CRIMSON_STEM).put(Blocks.CRIMSON_HYPHAE, Blocks.STRIPPED_CRIMSON_HYPHAE)
            .put(Blocks.MANGROVE_WOOD, Blocks.STRIPPED_MANGROVE_WOOD).put(Blocks.MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_LOG)
            .put(Blocks.BAMBOO_BLOCK, Blocks.STRIPPED_BAMBOO_BLOCK)
            .build();
    private static final Map<Block, BlockState> FLATTEN = ImmutableMap.<Block, BlockState>builder()
            .put(Blocks.GRASS_BLOCK, Blocks.DIRT_PATH.defaultBlockState()).put(Blocks.DIRT, Blocks.DIRT_PATH.defaultBlockState())
            .put(Blocks.PODZOL, Blocks.DIRT_PATH.defaultBlockState()).put(Blocks.COARSE_DIRT, Blocks.DIRT_PATH.defaultBlockState())
            .put(Blocks.MYCELIUM, Blocks.DIRT_PATH.defaultBlockState()).put(Blocks.ROOTED_DIRT, Blocks.DIRT_PATH.defaultBlockState())
            .build();

    private static volatile boolean inUse;
    private static Object stripTable;
    private static int stripSize = -1;
    private static BlockTransformer stripExtra;
    private static Object flattenTable;
    private static int flattenSize = -1;
    private static BlockTransformer flattenExtra;

    private LegacyToolTables() {
    }

    static Map<Block, Block> strippables() {
        inUse = true;
        return STRIP;
    }

    static Map<Block, BlockState> flattenables() {
        inUse = true;
        return FLATTEN;
    }

    public static boolean inUse() {
        return inUse;
    }

    public static synchronized BlockTransformer extra(final Holder<BlockTransformer> holder) {
        if (holder == null) {
            return null;
        }
        try {
            if (holder.is(BlockTransformers.AXE)) {
                final Map<Block, Block> table = LegacyAxeItem.STRIPPABLES;
                if (table != stripTable || table == null || table.size() != stripSize) {
                    stripTable = table;
                    stripSize = table == null ? -1 : table.size();
                    stripExtra = strip(table);
                }
                return stripExtra;
            }
            if (holder.is(BlockTransformers.SHOVEL)) {
                final Map<Block, BlockState> table = LegacyShovelItem.FLATTENABLES;
                if (table != flattenTable || table == null || table.size() != flattenSize) {
                    flattenTable = table;
                    flattenSize = table == null ? -1 : table.size();
                    flattenExtra = flatten(table);
                }
                return flattenExtra;
            }
        } catch (final RuntimeException | LinkageError e) {
            LegacyEvents.LOGGER.debug("Could not read the 1.21 tool tables", e);
        }
        return null;
    }

    public static InteractionResult apply(final BlockTransformer extra, final UseOnContext context) {
        return extra.transformBlock(context);
    }

    private static BlockTransformer strip(final Map<Block, Block> table) {
        if (table == null) {
            return null;
        }
        final RuleBasedStateProvider.Builder rules = RuleBasedStateProvider.builder();
        int added = 0;
        for (final Map.Entry<Block, Block> entry : table.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && STRIP.get(entry.getKey()) != entry.getValue()) {
                rules.ifTrueThenProvide(BlockPredicate.matchesBlocks(entry.getKey()), new CopyPropertiesProvider(entry.getValue()));
                added++;
            }
        }
        return added == 0 ? null : new BlockTransformer(List.of(
                BlockTransformer.BlockTransformData.builder(rules.build()).sound(SoundEvents.AXE_STRIP).build()));
    }

    private static BlockTransformer flatten(final Map<Block, BlockState> table) {
        if (table == null) {
            return null;
        }
        final RuleBasedStateProvider.Builder rules = RuleBasedStateProvider.builder();
        int added = 0;
        for (final Map.Entry<Block, BlockState> entry : table.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && FLATTEN.get(entry.getKey()) != entry.getValue()) {
                rules.ifTrueThenProvide(BlockPredicate.allOf(BlockPredicate.matchesBlocks(entry.getKey()),
                        BlockPredicate.matchesTag(Direction.UP, BlockTags.AIR)), entry.getValue());
                added++;
            }
        }
        return added == 0 ? null : new BlockTransformer(List.of(
                BlockTransformer.BlockTransformData.builder(rules.build()).sound(SoundEvents.SHOVEL_FLATTEN)
                        .disallowedFaces(List.of(Direction.DOWN)).build()));
    }
}

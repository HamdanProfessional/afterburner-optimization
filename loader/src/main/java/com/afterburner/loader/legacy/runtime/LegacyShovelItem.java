package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.BlockTransformers;

public class LegacyShovelItem extends LegacyDiggerItem {
    public static java.util.Map<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> FLATTENABLES =
            LegacyToolTables.flattenables();

    public LegacyShovelItem(final LegacyTier tier, final Item.Properties properties) {
        super(tier, BlockTags.MINEABLE_WITH_SHOVEL, shovelProperties(properties));
    }

    private static Item.Properties shovelProperties(final Item.Properties properties) {
        return properties.delayedComponent(DataComponents.BLOCK_TRANSFORMER,
                lookup -> lookup.getOrThrow(BlockTransformers.SHOVEL));
    }
}

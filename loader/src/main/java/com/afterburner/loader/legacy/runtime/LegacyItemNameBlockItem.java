package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public class LegacyItemNameBlockItem extends BlockItem {
    public LegacyItemNameBlockItem(final Block block, final Item.Properties properties) {
        super(block, properties.useItemDescriptionPrefix());
    }
}

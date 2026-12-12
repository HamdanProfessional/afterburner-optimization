package com.afterburner.loader.legacy.runtime;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;

public class LegacyPickaxeItem extends LegacyDiggerItem {
    public LegacyPickaxeItem(final LegacyTier tier, final Item.Properties properties) {
        super(tier, BlockTags.MINEABLE_WITH_PICKAXE, properties);
    }
}

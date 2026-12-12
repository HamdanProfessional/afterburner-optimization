package com.afterburner.loader.api.content;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public interface HotItem {
    Identifier id();

    Identifier slotId();

    Item item();

    ItemStack stack(int count);

    ItemSpec spec();

    boolean isBound();
}

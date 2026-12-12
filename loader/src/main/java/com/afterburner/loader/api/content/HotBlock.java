package com.afterburner.loader.api.content;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public interface HotBlock {
    Identifier id();

    Identifier slotId();

    BlockKind kind();

    Block block();

    Item item();

    BlockState defaultState();

    ItemStack stack(int count);

    BlockSpec spec();

    boolean isBound();
}

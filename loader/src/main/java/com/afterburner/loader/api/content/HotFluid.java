package com.afterburner.loader.api.content;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

public interface HotFluid {
    Identifier id();

    Identifier slotId();

    FlowingFluid source();

    FlowingFluid flowing();

    Block block();

    BlockState sourceBlockState();

    Item bucket();

    FluidSpec spec();

    boolean isBound();
}

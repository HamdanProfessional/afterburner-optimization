package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class LegacyBedBlockEntity extends BlockEntity {
    private DyeColor color;

    public LegacyBedBlockEntity(final BlockPos pos, final BlockState state) {
        super(LegacyTailHooks3.bedBlockEntityType(), pos, state);
    }

    public LegacyBedBlockEntity(final BlockPos pos, final BlockState state, final DyeColor color) {
        this(pos, state);
        this.color = color;
    }

    public DyeColor getColor() {
        return color;
    }

    public void setColor(final DyeColor color) {
        this.color = color;
    }
}

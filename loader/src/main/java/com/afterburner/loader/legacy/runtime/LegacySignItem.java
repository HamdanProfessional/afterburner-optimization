package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class LegacySignItem extends StandingAndWallBlockItem {
    public LegacySignItem(final Item.Properties properties, final Block standing, final Block wall) {
        super(standing, wall, Direction.UP, properties);
    }

    public LegacySignItem(final Item.Properties properties, final Block standing, final Block wall,
            final Direction direction) {
        super(standing, wall, direction, properties);
    }

    protected boolean updateCustomBlockEntityTag(final BlockPos pos, final Level level, final Player player,
            final ItemStack stack, final BlockState state) {
        return BlockItem.updateCustomBlockEntityTag(level, player, pos, stack);
    }
}

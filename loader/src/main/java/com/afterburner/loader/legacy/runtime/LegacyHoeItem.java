package com.afterburner.loader.legacy.runtime;

import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

public class LegacyHoeItem extends LegacyDiggerItem {
    public LegacyHoeItem(final LegacyTier tier, final Item.Properties properties) {
        super(tier, BlockTags.MINEABLE_WITH_HOE, hoeProperties(properties));
    }

    private static Item.Properties hoeProperties(final Item.Properties properties) {
        return properties.delayedComponent(DataComponents.BLOCK_TRANSFORMER,
                lookup -> lookup.getOrThrow(BlockTransformers.HOE));
    }

    public static Consumer<UseOnContext> changeIntoState(final BlockState state) {
        return context -> {
            final Level level = context.getLevel();
            final BlockPos pos = context.getClickedPos();
            level.setBlock(pos, state, 11);
            level.gameEvent(context.getPlayer(), GameEvent.BLOCK_CHANGE, pos);
        };
    }

    public static Consumer<UseOnContext> changeIntoStateAndDropItem(final BlockState state, final ItemLike item) {
        return context -> {
            changeIntoState(state).accept(context);
            Block.popResource(context.getLevel(), context.getClickedPos(), new ItemStack(item));
        };
    }

    public static boolean onlyIfAirAbove(final UseOnContext context) {
        return context.getClickedFace() != Direction.DOWN
                && context.getLevel().getBlockState(context.getClickedPos().above()).isAir();
    }
}

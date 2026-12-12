package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.item.component.Weapon;

public class LegacyAxeItem extends LegacyDiggerItem {
    public static java.util.Map<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.Block> STRIPPABLES =
            LegacyToolTables.strippables();

    public LegacyAxeItem(final LegacyTier tier, final Item.Properties properties) {
        super(tier, BlockTags.MINEABLE_WITH_AXE, axeProperties(properties),
                new Weapon(2, Weapon.AXE_DISABLES_BLOCKING_FOR_SECONDS));
    }

    private static Item.Properties axeProperties(final Item.Properties properties) {
        return properties.delayedComponent(DataComponents.BLOCK_TRANSFORMER,
                lookup -> lookup.getOrThrow(BlockTransformers.AXE));
    }

    public static net.minecraft.world.level.block.state.BlockState getAxeStrippingState(
            final net.minecraft.world.level.block.state.BlockState state) {
        final net.minecraft.world.level.block.Block stripped = STRIPPABLES.get(state.getBlock());
        if (stripped == null) {
            return null;
        }
        final net.minecraft.world.level.block.state.BlockState result = stripped.defaultBlockState();
        final net.minecraft.world.level.block.state.properties.EnumProperty<net.minecraft.core.Direction.Axis> axis =
                net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
        return state.hasProperty(axis) && result.hasProperty(axis) ? result.setValue(axis, state.getValue(axis)) : result;
    }
}

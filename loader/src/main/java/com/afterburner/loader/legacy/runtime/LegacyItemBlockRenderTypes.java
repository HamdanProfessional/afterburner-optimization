package com.afterburner.loader.legacy.runtime;

import java.util.function.Predicate;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Holder;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class LegacyItemBlockRenderTypes {
    public LegacyItemBlockRenderTypes() {
    }

    public static RenderType getChunkRenderType(final BlockState state) {
        return state.canOcclude() ? RenderTypes.solidMovingBlock() : RenderTypes.cutoutMovingBlock();
    }

    public static RenderType getMovingBlockRenderType(final BlockState state) {
        return getChunkRenderType(state);
    }

    public static RenderType getRenderType(final BlockState state, final boolean fabulous) {
        return getChunkRenderType(state);
    }

    public static RenderType getRenderType(final ItemStack stack, final boolean fabulous) {
        if (stack != null && stack.getItem() instanceof BlockItem item) {
            return getRenderType(item.getBlock().defaultBlockState(), fabulous);
        }
        return RenderTypes.solidMovingBlock();
    }

    public static RenderType getRenderLayer(final FluidState state) {
        return RenderTypes.translucentMovingBlock();
    }

    public static LegacyChunkRenderTypeSet getRenderLayers(final BlockState state) {
        return LegacyChunkRenderTypeSet.of(getChunkRenderType(state));
    }

    public static void setFancy(final boolean fancy) {
    }

    public static void setRenderLayer(final Block block, final RenderType type) {
    }

    public static void setRenderLayer(final Block block, final Predicate<RenderType> predicate) {
    }

    public static void setRenderLayer(final Fluid fluid, final RenderType type) {
    }

    public static void setRenderLayer(final Fluid fluid, final Predicate<RenderType> predicate) {
    }

    public static void setRenderLayer(final Holder<Block> block, final RenderType type) {
    }

    public static void setRenderLayer(final Holder<Block> block, final Predicate<RenderType> predicate) {
    }
}

package com.afterburner.loader.legacy.runtime;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

public interface LegacyBakedModelExtension {
    default List<BakedQuad> getQuads(final BlockState state, final Direction face, final RandomSource random,
            final ModelData data, final RenderType type) {
        return List.of();
    }

    default LegacyBakedModel applyTransform(final ItemDisplayContext context, final PoseStack pose, final boolean leftHand) {
        return this instanceof LegacyBakedModel model ? model : null;
    }

    default ModelData getModelData(final BlockAndTintGetter level, final BlockPos pos, final BlockState state, final ModelData data) {
        return data;
    }

    default LegacyChunkRenderTypeSet getRenderTypes(final BlockState state, final RandomSource random, final ModelData data) {
        return LegacyItemBlockRenderTypes.getRenderLayers(state);
    }

    default List<RenderType> getRenderTypes(final ItemStack stack, final boolean fabulous) {
        return List.of(RenderTypes.solidMovingBlock());
    }

    default List<LegacyBakedModel> getRenderPasses(final ItemStack stack, final boolean fabulous) {
        return this instanceof LegacyBakedModel model ? List.of(model) : List.of();
    }
}

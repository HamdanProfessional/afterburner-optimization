package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

public final class LegacyBlockRenderDispatcher implements ResourceManagerReloadListener {
    private final LegacyBlockModelShaper blockModelShaper;
    public ModelBlockRenderer modelRenderer;

    public LegacyBlockRenderDispatcher() {
        this(new LegacyBlockModelShaper(null), null, null);
    }

    public LegacyBlockRenderDispatcher(final LegacyBlockModelShaper blockModelShaper,
            final LegacyBlockEntityWithoutLevelRenderer renderer, final BlockColors colors) {
        this.blockModelShaper = blockModelShaper == null ? new LegacyBlockModelShaper(null) : blockModelShaper;
    }

    public LegacyBlockModelShaper getBlockModelShaper() {
        return blockModelShaper;
    }

    public ModelBlockRenderer getModelRenderer() {
        return null;
    }

    public LegacyBakedModel getBlockModel(final BlockState state) {
        return LegacyModels.emptyModel();
    }

    public void renderBreakingTexture(final BlockState state, final BlockPos pos, final BlockAndTintGetter level,
            final PoseStack pose, final VertexConsumer buffer) {
    }

    public void renderBatched(final BlockState state, final BlockPos pos, final BlockAndTintGetter level,
            final PoseStack pose, final VertexConsumer buffer, final boolean checkSides,
            final net.minecraft.util.RandomSource random) {
    }

    public void renderBatched(final BlockState state, final BlockPos pos, final BlockAndTintGetter level,
            final PoseStack pose, final VertexConsumer buffer, final boolean checkSides,
            final net.minecraft.util.RandomSource random, final net.minecraftforge.client.model.data.ModelData data,
            final net.minecraft.client.renderer.rendertype.RenderType type) {
    }

    public void renderLiquid(final BlockPos pos, final BlockAndTintGetter level, final VertexConsumer buffer,
            final BlockState state, final FluidState fluid) {
    }

    public void renderSingleBlock(final BlockState state, final PoseStack pose, final LegacyMultiBufferSource buffers,
            final int light, final int overlay) {
    }

    public void renderSingleBlock(final BlockState state, final PoseStack pose, final LegacyMultiBufferSource buffers,
            final int light, final int overlay, final net.minecraftforge.client.model.data.ModelData data) {
    }

    public void renderSingleBlock(final BlockState state, final PoseStack pose, final LegacyMultiBufferSource buffers,
            final int light, final int overlay, final net.minecraftforge.client.model.data.ModelData data,
            final net.minecraft.client.renderer.rendertype.RenderType type) {
    }

    @Override
    public void onResourceManagerReload(final ResourceManager manager) {
    }
}

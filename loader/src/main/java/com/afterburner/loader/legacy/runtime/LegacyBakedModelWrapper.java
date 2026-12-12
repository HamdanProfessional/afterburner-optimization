package com.afterburner.loader.legacy.runtime;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

public abstract class LegacyBakedModelWrapper<T extends LegacyBakedModel> implements LegacyBakedModel {
    protected final T originalModel;

    public LegacyBakedModelWrapper(final T originalModel) {
        this.originalModel = originalModel;
    }

    public List<BakedQuad> getQuads(final BlockState state, final Direction face, final RandomSource random) {
        return originalModel == null ? List.of() : originalModel.getQuads(state, face, random);
    }

    public List<BakedQuad> getQuads(final BlockState state, final Direction face, final RandomSource random,
            final ModelData data, final RenderType type) {
        return originalModel == null ? List.of() : originalModel.getQuads(state, face, random, data, type);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return originalModel != null && originalModel.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return originalModel != null && originalModel.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return originalModel != null && originalModel.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return originalModel != null && originalModel.isCustomRenderer();
    }

    public TextureAtlasSprite getParticleIcon() {
        return originalModel == null ? null : originalModel.getParticleIcon();
    }

    public TextureAtlasSprite getParticleIcon(final ModelData data) {
        return originalModel == null ? null : originalModel.getParticleIcon(data);
    }

    public ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    public LegacyItemOverrides getOverrides() {
        return LegacyItemOverrides.EMPTY;
    }

    public LegacyBakedModel applyTransform(final ItemDisplayContext context, final PoseStack pose, final boolean leftHand) {
        return this;
    }

    public List<LegacyBakedModel> getRenderPasses(final ItemStack stack, final boolean fabulous) {
        return originalModel == null ? List.of(this) : originalModel.getRenderPasses(stack, fabulous);
    }

    public LegacyChunkRenderTypeSet getRenderTypes(final BlockState state, final RandomSource random, final ModelData data) {
        return originalModel == null ? LegacyItemBlockRenderTypes.getRenderLayers(state)
                : originalModel.getRenderTypes(state, random, data);
    }

    public List<RenderType> getRenderTypes(final ItemStack stack, final boolean fabulous) {
        return originalModel == null ? List.of(RenderTypes.solidMovingBlock()) : originalModel.getRenderTypes(stack, fabulous);
    }

    public ModelData getModelData(final BlockAndTintGetter level, final BlockPos pos, final BlockState state,
            final ModelData data) {
        return originalModel == null ? data : originalModel.getModelData(level, pos, state, data);
    }
}

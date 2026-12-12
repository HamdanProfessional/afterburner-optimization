package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.resources.Identifier;

public final class LegacyModelBakerImpl implements ModelBaker {
    public LegacyModelBakerImpl(final ModelBakery bakery, final LegacyTextureGetter textureGetter,
            final LegacyModelResourceLocation location) {
    }

    public LegacyBakedModel bake(final Identifier id, final ModelState state) {
        return LegacyModels.emptyModel();
    }

    @Override
    public ResolvedModel getModel(final Identifier id) {
        return null;
    }

    @Override
    public BlockStateModelPart missingBlockModelPart() {
        return null;
    }

    @Override
    public MaterialBaker materials() {
        return null;
    }

    @Override
    public ModelBaker.Interner interner() {
        return null;
    }

    @Override
    public <T> T compute(final ModelBaker.SharedOperationKey<T> key) {
        return null;
    }
}

package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

public interface LegacyBakedModel extends LegacyBakedModelExtension {
    default List<BakedQuad> getQuads(final BlockState state, final Direction face, final RandomSource random) {
        return List.of();
    }

    default boolean useAmbientOcclusion() {
        return true;
    }

    default boolean isGui3d() {
        return usesBlockLight();
    }

    default boolean usesBlockLight() {
        return false;
    }

    default boolean isCustomRenderer() {
        return false;
    }

    default TextureAtlasSprite getParticleIcon() {
        return null;
    }

    default TextureAtlasSprite getParticleIcon(final ModelData data) {
        return getParticleIcon();
    }

    default ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    default LegacyItemOverrides getOverrides() {
        return LegacyItemOverrides.EMPTY;
    }

    default LegacyBakedModel self() {
        return this;
    }
}

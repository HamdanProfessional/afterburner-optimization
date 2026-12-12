package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.function.Function;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;

public interface LegacyUnbakedGeometry<T extends LegacyUnbakedGeometry<T>> {
    default LegacyBakedModel bake(final LegacyGeometryBakingContext context, final ModelBaker baker,
            final Function<Material, TextureAtlasSprite> sprites, final Object modelState,
            final LegacyItemOverrides overrides) {
        return null;
    }

    default void resolveParents(final Function<Identifier, UnbakedModel> models, final LegacyGeometryBakingContext context) {
    }

    default Set<String> getConfigurableComponentNames() {
        return Set.of();
    }
}

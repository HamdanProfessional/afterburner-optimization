package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;

@FunctionalInterface
public interface LegacyTextureGetter {
    TextureAtlasSprite get(LegacyModelResourceLocation location, Material material);
}

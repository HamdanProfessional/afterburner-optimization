package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.world.level.saveddata.maps.MapDecoration;

public class LegacyMapDecorationTextureManager extends LegacyTextureAtlasHolder {
    public LegacyMapDecorationTextureManager(final TextureManager manager) {
        super(manager, net.minecraft.client.renderer.Sheets.MAP_DECORATIONS_SHEET,
                net.minecraft.client.renderer.Sheets.MAP_DECORATIONS_SHEET);
    }

    public TextureAtlasSprite get(final MapDecoration decoration) {
        return null;
    }
}

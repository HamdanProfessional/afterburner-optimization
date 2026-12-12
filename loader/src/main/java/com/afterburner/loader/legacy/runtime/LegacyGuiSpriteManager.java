package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

public class LegacyGuiSpriteManager {
    private static final LegacyGuiSpriteManager INSTANCE = new LegacyGuiSpriteManager();
    private static final MethodHandle SPRITE_SCALING = findScaling();

    public LegacyGuiSpriteManager(final TextureManager textures) {
        this();
    }

    private LegacyGuiSpriteManager() {
    }

    public static LegacyGuiSpriteManager get() {
        return INSTANCE;
    }

    public TextureAtlasSprite getSprite(final Identifier sprite) {
        final TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
        return atlas.getSprite(sprite);
    }

    public GuiSpriteScaling getSpriteScaling(final TextureAtlasSprite sprite) {
        if (SPRITE_SCALING == null) {
            return null;
        }
        try {
            return (GuiSpriteScaling) SPRITE_SCALING.invoke(sprite);
        } catch (final Throwable e) {
            return null;
        }
    }

    private static MethodHandle findScaling() {
        try {
            return MethodHandles.privateLookupIn(GuiGraphicsExtractor.class, MethodHandles.lookup()).findStatic(
                    GuiGraphicsExtractor.class, "getSpriteScaling",
                    MethodType.methodType(GuiSpriteScaling.class, TextureAtlasSprite.class));
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}

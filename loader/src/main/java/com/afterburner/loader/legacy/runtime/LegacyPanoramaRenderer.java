package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.Panorama;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public class LegacyPanoramaRenderer {
    public static final Identifier PANORAMA_OVERLAY = Panorama.PANORAMA_OVERLAY;

    private static final LegacyPanoramaRenderer SCREEN = new LegacyPanoramaRenderer(null);

    private final @Nullable CubeMap cubeMap;

    public LegacyPanoramaRenderer(final @Nullable CubeMap cubeMap) {
        this.cubeMap = cubeMap;
    }

    public void render(final GuiGraphicsExtractor graphics, final int width, final int height, final float fade, final float partialTick) {
        Minecraft.getInstance().gameRenderer.panorama().extractRenderState(graphics, width, height);
    }

    public void registerTextures(final net.minecraft.client.renderer.texture.TextureManager textures) {
        if (cubeMap != null) {
            cubeMap.registerTextures(textures);
        }
    }

    public static LegacyPanoramaRenderer screenPanorama() {
        return SCREEN;
    }

    public static @Nullable CubeMap titleCubeMap() {
        return null;
    }
}

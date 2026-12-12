package com.afterburner.loader.legacy.runtime;

import java.util.function.Supplier;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.DynamicTexture;

public class LegacyDynamicTexture extends DynamicTexture {
    private static final Supplier<String> LABEL = () -> "legacy";
    private int id;

    public LegacyDynamicTexture(final NativeImage image) {
        super(LABEL, image);
    }

    public LegacyDynamicTexture(final int width, final int height, final boolean useCalloc) {
        super(LABEL, width, height, useCalloc);
    }

    public void bind() {
    }

    public int getId() {
        return this.id;
    }

    public void setFilter(final boolean blur, final boolean mipmap) {
    }

    public void releaseId() {
        this.id = 0;
    }
}

package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.texture.SpriteContents;

public class LegacySpriteContentsInterpolationData implements AutoCloseable {
    protected final SpriteContents contents;

    public LegacySpriteContentsInterpolationData(final SpriteContents contents) {
        this.contents = contents;
    }

    @Override
    public void close() {
    }
}

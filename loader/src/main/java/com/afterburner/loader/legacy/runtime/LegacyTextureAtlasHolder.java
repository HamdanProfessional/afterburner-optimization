package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public abstract class LegacyTextureAtlasHolder implements PreparableReloadListener, AutoCloseable {
    protected net.minecraft.client.renderer.texture.TextureAtlas textureAtlas;

    public LegacyTextureAtlasHolder(final TextureManager manager, final Identifier atlas, final Identifier texture) {
    }

    public LegacyTextureAtlasHolder(final TextureManager manager, final Identifier atlas, final Identifier texture,
            final Set<?> metadataSections) {
    }

    protected TextureAtlasSprite getSprite(final Identifier id) {
        return null;
    }

    @Override
    public CompletableFuture<Void> reload(final SharedState state, final Executor background,
            final PreparationBarrier barrier, final Executor game) {
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void close() {
    }
}

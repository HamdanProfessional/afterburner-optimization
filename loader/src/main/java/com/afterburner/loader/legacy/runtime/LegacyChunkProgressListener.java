package com.afterburner.loader.legacy.runtime;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public interface LegacyChunkProgressListener extends LevelLoadListener {
    void updateSpawnPos(ChunkPos pos);

    void onStatusChange(ChunkPos pos, ChunkStatus status);

    void start();

    void stop();

    static int calculateDiameter(final int radius) {
        return radius * 2 + 1;
    }

    @Override
    default void start(final LevelLoadListener.Stage stage, final int total) {
        start();
    }

    @Override
    default void update(final LevelLoadListener.Stage stage, final int done, final int total) {
    }

    @Override
    default void finish(final LevelLoadListener.Stage stage) {
        stop();
    }

    @Override
    default void updateFocus(final ResourceKey<Level> level, final ChunkPos pos) {
        updateSpawnPos(pos);
    }
}

package com.afterburner.loader.legacy.runtime;

public interface LegacySpriteTicker {
    void tick();

    default void tickAndUpload() {
    }

    default void close() {
    }
}

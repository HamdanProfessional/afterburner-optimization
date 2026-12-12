package com.afterburner.loader.legacy.runtime;

public interface LegacyShader {
    default int getId() {
        return 0;
    }

    default void markDirty() {
    }

    default void attachToProgram() {
    }
}

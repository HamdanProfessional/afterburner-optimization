package com.afterburner.loader.legacy.runtime;

public enum LegacyFogShape {
    SPHERE,
    CYLINDER;

    public int getIndex() {
        return ordinal();
    }
}

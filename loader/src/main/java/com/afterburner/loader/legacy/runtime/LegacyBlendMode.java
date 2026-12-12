package com.afterburner.loader.legacy.runtime;

public class LegacyBlendMode {
    public LegacyBlendMode() {
    }

    public LegacyBlendMode(final int source, final int dest, final int func) {
    }

    public LegacyBlendMode(final int source, final int dest, final int sourceAlpha, final int destAlpha, final int func) {
    }

    public void apply() {
    }

    public boolean isOpaque() {
        return true;
    }

    public static int stringToBlendFunc(final String name) {
        return 0;
    }

    public static int stringToBlendFactor(final String name) {
        return 0;
    }
}

package com.afterburner.loader.legacy.runtime;

public final class LegacyCommonInputs {
    private LegacyCommonInputs() {
    }

    public static boolean selected(final int key) {
        return key == 257 || key == 32 || key == 335;
    }
}

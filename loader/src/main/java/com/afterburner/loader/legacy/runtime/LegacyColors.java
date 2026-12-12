package com.afterburner.loader.legacy.runtime;

import net.minecraft.util.Mth;

public class LegacyColors {
    public LegacyColors() {
    }

    public static int alpha(final int value) {
        return value >>> 24;
    }

    public static int red(final int value) {
        return value & 255;
    }

    public static int green(final int value) {
        return value >> 8 & 255;
    }

    public static int blue(final int value) {
        return value >> 16 & 255;
    }

    public static int transparent(final int value) {
        return value & 0xFFFFFF;
    }

    public static int opaque(final int value) {
        return value | 0xFF000000;
    }

    public static int color(final int alpha, final int red, final int green, final int blue) {
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    public static int color(final int alpha, final int rgb) {
        return alpha << 24 | rgb & 0xFFFFFF;
    }

    public static int fromArgb32(final int value) {
        return (value & 0xFF00FF00) | (value & 0xFF0000) >> 16 | (value & 0xFF) << 16;
    }

    public static int lerp(final float delta, final int first, final int second) {
        final int b3 = Mth.lerpInt(delta, first >>> 24, second >>> 24);
        final int b2 = Mth.lerpInt(delta, first >> 16 & 255, second >> 16 & 255);
        final int b1 = Mth.lerpInt(delta, first >> 8 & 255, second >> 8 & 255);
        final int b0 = Mth.lerpInt(delta, first & 255, second & 255);
        return b3 << 24 | b2 << 16 | b1 << 8 | b0;
    }
}

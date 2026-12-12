package com.afterburner.loader.api;

public final class KeyModifiers {
    public static final int NONE = 0;
    public static final int SHIFT = 1;
    public static final int CONTROL = 2;
    public static final int ALT = 4;
    public static final int ALL = SHIFT | CONTROL | ALT;

    private KeyModifiers() {}

    public static int of(final boolean shift, final boolean control, final boolean alt) {
        return (shift ? SHIFT : 0) | (control ? CONTROL : 0) | (alt ? ALT : 0);
    }

    public static String describe(final int mask) {
        final StringBuilder text = new StringBuilder();
        if ((mask & CONTROL) != 0) {
            text.append("Ctrl+");
        }
        if ((mask & SHIFT) != 0) {
            text.append("Shift+");
        }
        if ((mask & ALT) != 0) {
            text.append("Alt+");
        }
        return text.toString();
    }
}

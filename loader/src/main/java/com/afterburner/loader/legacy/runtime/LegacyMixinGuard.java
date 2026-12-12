package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class LegacyMixinGuard {
    private static final Set<String> OFF = ConcurrentHashMap.newKeySet();
    private static volatile boolean anyOff;

    private LegacyMixinGuard() {
    }

    public static boolean off(final String key) {
        return anyOff && OFF.contains(key);
    }

    public static void failed(final String key, final LinkageError error) {
        failed(key, (Throwable) error);
    }

    public static void failed(final String key, final Throwable error) {
        final LinkageError gap = gapIn(error);
        if (gap == null) {
            throw LegacyMixinGuard.<RuntimeException>sneaky(error);
        }
        anyOff = true;
        if (OFF.add(key)) {
            final int bar = key.indexOf('|');
            final String modId = bar < 0 ? "" : key.substring(0, bar);
            final String what = bar < 0 ? key : key.substring(bar + 1);
            LegacyNotices.mixinHandler(modId, what, LegacyNotices.reason(gap));
        }
    }

    private static LinkageError gapIn(final Throwable error) {
        Throwable at = error;
        for (int depth = 0; at != null && depth < 16; depth++, at = at.getCause()) {
            if (at instanceof LinkageError linkage) {
                return gap(linkage) ? linkage : null;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(final Throwable error) throws T {
        throw (T) error;
    }

    private static boolean gap(final LinkageError error) {
        if (error instanceof ExceptionInInitializerError) {
            final Throwable cause = error.getCause();
            return cause == null || cause instanceof LinkageError;
        }
        return true;
    }
}

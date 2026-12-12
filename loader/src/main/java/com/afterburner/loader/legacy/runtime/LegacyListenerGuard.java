package com.afterburner.loader.legacy.runtime;

import java.util.function.Consumer;

final class LegacyListenerGuard implements Consumer<Object> {
    private volatile boolean enabled = true;
    private final Consumer<Object> call;
    private final String modId;
    private final String event;
    private final String what;

    LegacyListenerGuard(final Consumer<Object> call, final String modId, final String event, final String what) {
        this.call = call;
        this.modId = modId;
        this.event = event;
        this.what = what;
    }

    @Override
    public void accept(final Object event) {
        if (!enabled) {
            return;
        }
        try {
            final int mark = LegacyAfterListener.enter();
            try {
                call.accept(event);
            } finally {
                LegacyAfterListener.exit(mark);
            }
        } catch (final LinkageError e) {
            if (!gap(e)) {
                throw e;
            }
            turnOff(e);
        } catch (final RuntimeException e) {
            final LinkageError gap = wrappedGap(e);
            if (gap != null) {
                turnOff(gap);
            } else if (LegacyHooks.leftOutEntry(e) || castGap(e)) {
                turnOff(e);
            } else {
                throw e;
            }
        }
    }

    static boolean castGap(final RuntimeException error) {
        if (!(error instanceof ClassCastException) || error.getMessage() == null) {
            return false;
        }
        final String message = error.getMessage();
        return message.startsWith("class com.afterburner.loader.legacy.runtime.")
                || message.startsWith("class net.minecraft.") && !message.contains("cannot be cast to class net.minecraft.")
                        && !message.contains("cannot be cast to class java.");
    }

    static LinkageError wrappedGap(final RuntimeException error) {
        Throwable at = error.getCause();
        for (int depth = 0; at != null && depth < 16; depth++, at = at.getCause()) {
            if (at instanceof LinkageError linkage) {
                return gap(linkage) ? linkage : null;
            }
        }
        return null;
    }

    static boolean gap(final LinkageError error) {
        if (error instanceof ExceptionInInitializerError) {
            final Throwable cause = error.getCause();
            return cause == null || cause instanceof LinkageError;
        }
        return true;
    }

    private void turnOff(final Throwable error) {
        synchronized (this) {
            if (!enabled) {
                return;
            }
            enabled = false;
        }
        LegacyNotices.turnedOff(modId, event, what, LegacyNotices.reason(error));
    }
}

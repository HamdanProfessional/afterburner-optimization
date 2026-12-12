package com.afterburner.loader.legacy.runtime;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;

public final class LegacyButtonHooks {
    private static final Set<Class<?>> BROKEN = ConcurrentHashMap.newKeySet();

    private LegacyButtonHooks() {
    }

    public static boolean broken(final Object button) {
        return !BROKEN.isEmpty() && BROKEN.contains(button.getClass());
    }

    public static void failed(final Object button, final Throwable error) throws Throwable {
        final Throwable gap;
        if (error instanceof LinkageError linkage) {
            gap = LegacyListenerGuard.gap(linkage) ? linkage : null;
        } else if (error instanceof RuntimeException runtime) {
            final LinkageError wrapped = LegacyListenerGuard.wrappedGap(runtime);
            gap = wrapped != null ? wrapped : LegacyHooks.leftOutEntry(runtime) ? runtime : null;
        } else {
            gap = null;
        }
        if (gap == null) {
            throw error;
        }
        if (BROKEN.add(button.getClass())) {
            LegacyEvents.LOGGER.warn("1.21 button {} draws with something 26.3 lacks ({}); it is drawn the plain way",
                    button.getClass().getName(), LegacyNotices.reason(gap));
        }
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static int labelColor(final Object button) {
        return ((AbstractWidget) button).active ? 0xFFFFFFFF : 0xFFA0A0A0;
    }
}

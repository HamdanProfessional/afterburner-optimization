package com.afterburner.loader.forge;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.MSG;
import org.lwjgl.system.windows.User32;

final class WindowHeartbeat {
    private static final boolean WINDOWS = Platform.get() == Platform.WINDOWS;
    private static boolean broken;

    private WindowHeartbeat() {
    }

    static void beat() {
        if (!WINDOWS || broken) {
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            User32.PeekMessage(MSG.malloc(stack), 0L, 0, 0, User32.PM_NOREMOVE);
        } catch (final RuntimeException | LinkageError e) {
            broken = true;
            LiveForgeMods.LOGGER.debug("Could not look at the window's messages", e);
        }
    }
}

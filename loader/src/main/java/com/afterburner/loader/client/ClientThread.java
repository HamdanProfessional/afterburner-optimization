package com.afterburner.loader.client;

import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.Executor;

public final class ClientThread {
    private ClientThread() {
    }

    public static @Nullable Executor executorUnlessCurrent() {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.isSameThread() ? null : minecraft;
    }

    public static boolean inWorld() {
        return Minecraft.getInstance().player != null;
    }
}

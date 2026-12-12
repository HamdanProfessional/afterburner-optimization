package com.afterburner.loader.client;

import com.afterburner.loader.AfterburnerLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.client.gui.LoadingErrorScreen;
import net.minecraftforge.client.loading.ClientModLoader;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.fml.ModLoadingWarning;

import java.util.List;
import java.util.concurrent.TimeUnit;

public final class LoadWarningRecovery {
    private static final long POLL_MILLIS = 250;
    private static final long SETTLED_MILLIS = TimeUnit.MINUTES.toMillis(2);

    private LoadWarningRecovery() {}

    public static void start() {
        final Thread watcher = new Thread(LoadWarningRecovery::watch, "Afterburner load-warning recovery");
        watcher.setDaemon(true);
        watcher.start();
    }

    private static void watch() {
        long settledSince = -1;
        while (true) {
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (final InterruptedException e) {
                return;
            }
            final Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.gui == null || ClientModLoader.isLoading()) {
                continue;
            }
            final Screen screen = minecraft.gui.screen();
            final boolean busesOn = TickEvent.ClientTickEvent.Post.BUS.hasListeners();
            if (busesOn) {
                if (minecraft.level != null || screen instanceof TitleScreen) {
                    final long now = System.currentTimeMillis();
                    if (settledSince < 0) {
                        settledSince = now;
                    } else if (now - settledSince > SETTLED_MILLIS) {
                        return;
                    }
                }
                continue;
            }
            settledSince = -1;
            if (screen instanceof LoadingErrorScreen || !ModLoader.isLoadingStateValid() || ModLoader.getWarnings().isEmpty()) {
                continue;
            }
            try {
                if (minecraft.submit(LoadWarningRecovery::restart).get(10, TimeUnit.SECONDS)) {
                    return;
                }
            } catch (final Exception e) {
                AfterburnerLoader.LOGGER.error("Could not restart Forge's event buses after the mod loading warnings", e);
                return;
            }
        }
    }

    private static boolean restart() {
        final Minecraft minecraft = Minecraft.getInstance();
        if (TickEvent.ClientTickEvent.Post.BUS.hasListeners() || minecraft.gui.screen() instanceof LoadingErrorScreen) {
            return false;
        }
        BusGroup.DEFAULT.startup();
        final List<ModLoadingWarning> warnings = ModLoader.getWarnings();
        AfterburnerLoader.LOGGER.warn("Forge switched off all mod events because mod loading reported {} warning(s), and left them "
                + "off after its warning screen closed; Afterburner Loader switched them back on. The warnings:", warnings.size());
        for (final ModLoadingWarning warning : warnings) {
            AfterburnerLoader.LOGGER.warn("  {}", warning.formatToString());
        }
        return true;
    }
}

package com.afterburner.loader.forge;

import com.afterburner.loader.Config;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class ModsFolderWatcher {
    private record Seen(long size, long modified, boolean handled) {
    }

    private static final Map<Path, Seen> SEEN = new HashMap<>();
    private static boolean baselined;

    private ModsFolderWatcher() {
    }

    public static synchronized void poll() {
        if (!Config.liveLoadNewMods) {
            baselined = false;
            SEEN.clear();
            return;
        }
        final Map<Path, Seen> now = list();
        if (!baselined) {
            now.forEach((path, seen) -> SEEN.put(path, new Seen(seen.size(), seen.modified(), true)));
            baselined = true;
            return;
        }
        SEEN.keySet().retainAll(now.keySet());
        final java.util.List<Path> ready = new java.util.ArrayList<>();
        for (final Map.Entry<Path, Seen> entry : now.entrySet()) {
            final Path jar = entry.getKey();
            final Seen current = entry.getValue();
            final Seen previous = SEEN.get(jar);
            if (LiveForgeMods.isClaimed(jar)) {
                SEEN.put(jar, new Seen(current.size(), current.modified(), true));
            } else if (com.afterburner.loader.hot.HotModFiles.isHotMod(jar)) {
                SEEN.put(jar, new Seen(current.size(), current.modified(), true));
            } else if (previous == null || !sameContent(previous, current)) {
                SEEN.put(jar, new Seen(current.size(), current.modified(), false));
            } else if (!previous.handled()) {
                SEEN.put(jar, new Seen(current.size(), current.modified(), true));
                ready.add(jar);
            }
        }
        for (final Path jar : LiveForgeMods.dependentsFirst(ready)) {
            load(jar, ready.stream().filter(other -> !other.equals(jar)).toList());
        }
    }

    private static boolean sameContent(final Seen a, final Seen b) {
        return a.size() == b.size() && a.modified() == b.modified();
    }

    private static Map<Path, Seen> list() {
        final Map<Path, Seen> jars = new HashMap<>();
        final Path dir = FMLPaths.MODSDIR.get();
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(path -> path.getFileName().toString().endsWith(".jar") && Files.isRegularFile(path)).forEach(path -> {
                try {
                    jars.put(path.toAbsolutePath().normalize(),
                            new Seen(Files.size(path), Files.getLastModifiedTime(path).toMillis(), false));
                } catch (final IOException ignored) {
                }
            });
        } catch (final IOException e) {
            LiveForgeMods.LOGGER.debug("Could not list {}", dir, e);
        }
        return jars;
    }

    private static void load(final Path jar, final java.util.List<Path> companions) {
        LiveForgeMods.LOGGER.info("New mod in mods/: {}", jar.getFileName());
        tell(Component.literal("New mod in mods/: loading " + jar.getFileName() + "...").withStyle(ChatFormatting.GRAY));
        LiveForgeMods.load(jar, companions).whenComplete((result, error) -> {
            if (error == null) {
                tell(Component.literal("Loaded " + result.name() + " (" + result.summary() + ")").withStyle(ChatFormatting.GREEN));
                for (final String warning : result.warnings()) {
                    tell(Component.literal(" ! " + warning).withStyle(ChatFormatting.YELLOW));
                }
                return;
            }
            final Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            if (cause instanceof LiveLoadException.AlreadyLoaded && LiveForgeMods.isClaimed(jar)) {
                return;
            }
            if (cause instanceof LiveLoadException.AlreadyLoaded) {
                tell(Component.literal(jar.getFileName() + " changed, but " + cause.getMessage()
                        + "; the new version is used from the next start").withStyle(ChatFormatting.YELLOW));
            } else if (cause instanceof LiveLoadException.Incompatible) {
                tell(Component.literal("Could not load " + jar.getFileName() + ": " + cause.getMessage()
                        + ". Take it out of mods/ before the next start").withStyle(ChatFormatting.RED));
            } else {
                tell(Component.literal("Could not load " + jar.getFileName() + ": " + cause.getMessage()).withStyle(ChatFormatting.RED));
            }
        });
    }

    static void tell(final Component message) {
        if (FMLEnvironment.dist.isClient()) {
            LiveClient.execute(() -> LiveClient.showMessage(message));
            return;
        }
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            final Set<ServerPlayer> ops = new HashSet<>();
            for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (server.getPlayerList().isOp(player.nameAndId())) {
                    ops.add(player);
                }
            }
            ops.forEach(player -> player.sendSystemMessage(message));
            server.sendSystemMessage(message);
        });
    }
}

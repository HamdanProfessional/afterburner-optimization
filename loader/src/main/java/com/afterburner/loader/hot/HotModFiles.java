package com.afterburner.loader.hot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HotModFiles {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    static final String DESCRIPTOR = "afterburner.mod.json";
    private static final String MODS_TOML = "META-INF/mods.toml";

    private record Checked(long size, long modified, boolean hotMod) {}

    private static final Map<Path, Checked> CHECKED = new ConcurrentHashMap<>();

    private HotModFiles() {}

    public static Path directory() {
        final Path dir = FMLPaths.MODSDIR.get();
        try {
            Files.createDirectories(dir);
        } catch (final IOException e) {
            LOGGER.warn("Could not create {}", dir, e);
        }
        return dir;
    }

    public static boolean anyPresent() {
        final Path dir = directory();
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.filter(path -> !path.getFileName().toString().startsWith(".")).anyMatch(HotModFiles::isHotMod);
        } catch (final IOException e) {
            LOGGER.warn("Could not scan {} for hot mods", dir, e);
            return false;
        }
    }

    public static boolean anyLegacyPresent() {
        final Path dir = FMLPaths.MODSDIR.get().resolve("legacy");
        if (!Files.isDirectory(dir)) {
            return false;
        }
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.anyMatch(path -> {
                final String name = path.getFileName().toString();
                return !name.startsWith(".") && name.endsWith(".jar") && Files.isRegularFile(path);
            });
        } catch (final IOException e) {
            LOGGER.warn("Could not scan {} for 1.21 mods", dir, e);
            return false;
        }
    }

    public static boolean isHotMod(final Path path) {
        if (Files.isDirectory(path)) {
            return Files.isRegularFile(path.resolve(DESCRIPTOR)) && !Files.isRegularFile(path.resolve(MODS_TOML));
        }
        if (!path.getFileName().toString().endsWith(".jar") || !Files.isRegularFile(path)) {
            return false;
        }
        final Path key = path.toAbsolutePath().normalize();
        try {
            final long size = Files.size(key);
            final long modified = Files.getLastModifiedTime(key).toMillis();
            final Checked known = CHECKED.get(key);
            if (known != null && known.size() == size && known.modified() == modified) {
                return known.hotMod();
            }
            boolean hotMod;
            try (ZipFile zip = new ZipFile(key.toFile())) {
                hotMod = zip.getEntry(DESCRIPTOR) != null && zip.getEntry(MODS_TOML) == null;
            } catch (final IOException e) {
                return false;
            }
            CHECKED.put(key, new Checked(size, modified, hotMod));
            return hotMod;
        } catch (final IOException e) {
            return false;
        }
    }

    public static void moveOldFolder() {
        final Path old = FMLPaths.GAMEDIR.get().resolve("hotmods");
        if (!Files.isDirectory(old)) {
            return;
        }
        final Path mods = directory();
        try (Stream<Path> entries = Files.list(old)) {
            for (final Path entry : entries.toList()) {
                if (!isHotMod(entry)) {
                    continue;
                }
                final Path target = mods.resolve(entry.getFileName().toString());
                if (Files.exists(target)) {
                    LOGGER.warn("Hot mods are read from mods/ now; {} stays in hotmods/ because mods/ already has a file of that name", entry.getFileName());
                    continue;
                }
                try {
                    Files.move(entry, target);
                    LOGGER.info("Hot mods are read from mods/ now: moved {} there from hotmods/", entry.getFileName());
                } catch (final IOException e) {
                    LOGGER.warn("Could not move {} from hotmods/ to mods/", entry.getFileName(), e);
                }
            }
        } catch (final IOException e) {
            LOGGER.warn("Could not read {}", old, e);
            return;
        }
        try (Stream<Path> left = Files.list(old)) {
            if (left.findAny().isEmpty()) {
                Files.delete(old);
            } else {
                LOGGER.warn("hotmods/ is no longer read; put hot mods into mods/. What is left in {} is not loaded", old);
            }
        } catch (final IOException e) {
            LOGGER.debug("Could not tidy up {}", old, e);
        }
    }
}

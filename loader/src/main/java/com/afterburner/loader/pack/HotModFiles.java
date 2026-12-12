package com.afterburner.loader.pack;

import com.afterburner.loader.AfterburnerLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class HotModFiles {
    private static final long MAX_FILE = 16L * 1024 * 1024;

    record Contents(PackOutput assets, PackOutput data) {}

    private record Cached(long modified, Contents files) {}

    private static final Map<Path, Cached> CACHE = new ConcurrentHashMap<>();

    private HotModFiles() {}

    static Contents read(final Path source) {
        final long modified = modified(source);
        final Cached cached = CACHE.get(source);
        if (cached != null && cached.modified == modified) {
            return cached.files;
        }
        final PackOutput assets = new PackOutput();
        final PackOutput data = new PackOutput();
        try {
            if (Files.isDirectory(source)) {
                readDirectory(source, assets, data);
            } else if (Files.isRegularFile(source)) {
                readJar(source, assets, data);
            }
        } catch (final IOException | RuntimeException e) {
            AfterburnerLoader.LOGGER.warn("Could not read resources of hot mod {}", source, e);
        }
        final Contents files = new Contents(assets, data);
        CACHE.keySet().removeIf(path -> !Files.exists(path));
        CACHE.put(source, new Cached(modified, files));
        return files;
    }

    private static void readJar(final Path jar, final PackOutput assets, final PackOutput data) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            final Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                final ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || entry.getSize() > MAX_FILE) {
                    continue;
                }
                final String name = entry.getName().replace('\\', '/');
                if (name.contains("..")) {
                    continue;
                }
                final PackOutput target = name.startsWith("assets/") ? assets : name.startsWith("data/") ? data : null;
                if (target != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        target.bytes(name, in.readAllBytes());
                    }
                }
            }
        }
    }

    private static void readDirectory(final Path root, final PackOutput assets, final PackOutput data) throws IOException {
        for (final String top : new String[]{"assets", "data"}) {
            final Path dir = root.resolve(top);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            final PackOutput target = top.equals("assets") ? assets : data;
            try (Stream<Path> walk = Files.walk(dir)) {
                for (final Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                    if (Files.size(file) <= MAX_FILE) {
                        target.bytes(root.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
                    }
                }
            }
        }
    }

    static long modified(final Path source) {
        try {
            if (Files.isDirectory(source)) {
                long newest = Files.getLastModifiedTime(source).toMillis();
                try (Stream<Path> walk = Files.walk(source)) {
                    for (final Path file : (Iterable<Path>) walk::iterator) {
                        newest = Math.max(newest, Files.getLastModifiedTime(file).toMillis());
                    }
                }
                return newest;
            }
            return Files.getLastModifiedTime(source).toMillis() ^ (Files.size(source) << 20);
        } catch (final IOException e) {
            return -1L;
        }
    }
}

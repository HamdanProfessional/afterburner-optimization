package com.afterburner.loader.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class PackOutput {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
            .serializeSpecialFloatingPointValues().create();

    private final TreeMap<String, byte[]> files = new TreeMap<>();

    public Map<String, byte[]> files() {
        return files;
    }

    public boolean has(final String path) {
        return files.containsKey(path);
    }

    public byte[] get(final String path) {
        return files.get(path);
    }

    public void bytes(final String path, final byte[] content) {
        files.put(clean(path), content);
    }

    public void text(final String path, final String content) {
        bytes(path, content.getBytes(StandardCharsets.UTF_8));
    }

    public void json(final String path, final JsonElement json) {
        text(path, GSON.toJson(json));
    }

    public void mergeJson(final String path, final JsonElement json) {
        final String key = clean(path);
        final byte[] existing = files.get(key);
        if (existing == null || !json.isJsonObject()) {
            json(key, json);
            return;
        }
        final JsonElement old;
        try {
            old = JsonParser.parseString(new String(existing, StandardCharsets.UTF_8));
        } catch (final RuntimeException e) {
            json(key, json);
            return;
        }
        if (!old.isJsonObject()) {
            json(key, json);
            return;
        }
        if (isTag(key)) {
            json(key, mergeTags(old.getAsJsonObject(), json.getAsJsonObject()));
        } else if (isLang(key)) {
            final JsonObject merged = old.getAsJsonObject().deepCopy();
            json.getAsJsonObject().entrySet().forEach(entry -> merged.add(entry.getKey(), entry.getValue()));
            json(key, merged);
        } else if (isAtlas(key)) {
            final JsonObject merged = old.getAsJsonObject().deepCopy();
            final JsonArray sources = merged.has("sources") && merged.get("sources").isJsonArray()
                    ? merged.getAsJsonArray("sources") : new JsonArray();
            final JsonElement added = json.getAsJsonObject().get("sources");
            if (added != null && added.isJsonArray()) {
                sources.addAll(added.getAsJsonArray());
            }
            merged.add("sources", sources);
            json(key, merged);
        } else {
            json(key, json);
        }
    }

    static boolean isTag(final String path) {
        return path.startsWith("data/") && path.contains("/tags/") && path.endsWith(".json");
    }

    static boolean isLang(final String path) {
        return path.startsWith("assets/") && path.contains("/lang/") && path.endsWith(".json");
    }

    static boolean isAtlas(final String path) {
        return path.startsWith("assets/") && path.contains("/atlases/") && path.endsWith(".json");
    }

    static boolean isMergeable(final String path) {
        return isTag(path) || isLang(path) || isAtlas(path);
    }

    public void addAll(final PackOutput other) {
        for (final Map.Entry<String, byte[]> entry : other.files.entrySet()) {
            if (isMergeable(entry.getKey()) && files.containsKey(entry.getKey())) {
                try {
                    mergeJson(entry.getKey(), JsonParser.parseString(new String(entry.getValue(), StandardCharsets.UTF_8)));
                    continue;
                } catch (final RuntimeException ignored) {
                }
            }
            files.put(entry.getKey(), entry.getValue());
        }
    }

    private static JsonObject mergeTags(final JsonObject a, final JsonObject b) {
        final JsonObject merged = new JsonObject();
        final boolean replace = (a.has("replace") && a.get("replace").getAsBoolean())
                || (b.has("replace") && b.get("replace").getAsBoolean());
        if (replace) {
            merged.addProperty("replace", true);
        }
        final Set<String> seen = new LinkedHashSet<>();
        final JsonArray values = new JsonArray();
        for (final JsonObject source : List.of(a, b)) {
            if (source.has("values") && source.get("values").isJsonArray()) {
                for (final JsonElement value : source.getAsJsonArray("values")) {
                    if (seen.add(value.toString())) {
                        values.add(value);
                    }
                }
            }
        }
        merged.add("values", values);
        return merged;
    }

    private static String clean(final String path) {
        String clean = path.replace('\\', '/');
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        return clean;
    }

    public String hash() {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-1");
            for (final Map.Entry<String, byte[]> entry : files.entrySet()) {
                digest.update(entry.getKey().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(entry.getValue());
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public void syncTo(final Path root) throws IOException {
        Files.createDirectories(root);
        for (final Map.Entry<String, byte[]> entry : files.entrySet()) {
            final Path target = root.resolve(entry.getKey()).normalize();
            if (!target.startsWith(root)) {
                continue;
            }
            if (Files.isRegularFile(target) && Arrays.equals(Files.readAllBytes(target), entry.getValue())) {
                continue;
            }
            Files.createDirectories(target.getParent());
            Files.write(target, entry.getValue());
        }
        final List<Path> stale = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile).forEach(file -> {
                final String relative = root.relativize(file).toString().replace('\\', '/');
                if (!files.containsKey(relative)) {
                    stale.add(file);
                }
            });
        }
        for (final Path file : stale) {
            Files.deleteIfExists(file);
        }
        deleteEmptyDirectories(root);
    }

    private static void deleteEmptyDirectories(final Path root) throws IOException {
        final List<Path> directories = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isDirectory).filter(dir -> !dir.equals(root)).forEach(directories::add);
        }
        directories.sort((a, b) -> b.getNameCount() - a.getNameCount());
        for (final Path directory : directories) {
            try (Stream<Path> list = Files.list(directory)) {
                if (list.findAny().isEmpty()) {
                    Files.deleteIfExists(directory);
                }
            }
        }
    }

    public static PackOutput read(final Path root) throws IOException {
        final PackOutput output = new PackOutput();
        if (!Files.isDirectory(root)) {
            return output;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (final Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                output.bytes(root.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
            }
        }
        return output;
    }

    public byte[] zip() throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (final Map.Entry<String, byte[]> entry : files.entrySet()) {
                final ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTime(0L);
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    public static PackOutput unzip(final byte[] data, final long maxBytes) throws IOException {
        final PackOutput output = new PackOutput();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(data))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                final String name = clean(entry.getName());
                if (name.contains("..") || !(name.startsWith("assets/") || name.equals("pack.mcmeta")
                        || name.equals("pack.png"))) {
                    continue;
                }
                final byte[] content = zip.readAllBytes();
                total += content.length;
                if (total > maxBytes) {
                    throw new IOException("Resource pack is larger than " + maxBytes + " bytes");
                }
                output.bytes(name, content);
            }
        }
        return output;
    }
}

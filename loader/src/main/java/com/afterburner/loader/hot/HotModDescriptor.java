package com.afterburner.loader.hot;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public record HotModDescriptor(
        String id,
        String name,
        String version,
        String description,
        String author,
        String entrypoint,
        List<String> requires,
        String side
) {
    private static final Gson GSON = new Gson();
    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z][a-z0-9_.-]{1,63}$");
    private static final Pattern CLASS_PATTERN =
            Pattern.compile("^[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+$");
    private static final Set<String> SIDES = Set.of("both", "client", "server");

    public static HotModDescriptor read(final Path source) throws HotModException {
        final String json = readJson(source);
        if (json == null) {
            throw new HotModException("No afterburner.mod.json found in " + source);
        }

        final Raw raw;
        try {
            raw = GSON.fromJson(json, Raw.class);
        } catch (final JsonSyntaxException e) {
            throw new HotModException("Invalid afterburner.mod.json in " + source, e);
        }
        if (raw == null) {
            throw new HotModException("Empty afterburner.mod.json in " + source);
        }

        final String id = raw.id == null ? "" : raw.id.trim();
        if (!ID_PATTERN.matcher(id).matches()) {
            throw new HotModException("Invalid hot mod id '" + id
                    + "' (expected lowercase letters, digits, '_', '.' or '-', starting with a letter)");
        }

        final String entrypoint = raw.entrypoint == null ? "" : raw.entrypoint.trim();
        if (!CLASS_PATTERN.matcher(entrypoint).matches()) {
            throw new HotModException("Invalid entrypoint class '" + entrypoint + "'");
        }

        final String name = blankTo(raw.name, id);
        final String version = blankTo(raw.version, "1.0.0");
        final String description = raw.description == null ? "" : raw.description;
        final String author = raw.author == null ? "" : raw.author;

        final String side = blankTo(raw.side, "both").toLowerCase(Locale.ROOT);
        if (!SIDES.contains(side)) {
            throw new HotModException("Invalid side '" + side + "' (expected both, client or server)");
        }

        final List<String> requires = raw.requires == null ? List.of() : List.copyOf(raw.requires);

        return new HotModDescriptor(id, name, version, description, author, entrypoint, requires, side);
    }

    private static String readJson(final Path source) throws HotModException {
        try {
            if (Files.isDirectory(source)) {
                final Path file = source.resolve("afterburner.mod.json");
                return Files.isRegularFile(file)
                        ? Files.readString(file, StandardCharsets.UTF_8)
                        : null;
            }

            try (ZipFile zip = new ZipFile(source.toFile())) {
                ZipEntry entry = zip.getEntry("afterburner.mod.json");
                if (entry == null) {
                    entry = zip.getEntry("META-INF/afterburner.mod.json");
                }
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    }
                }
                if (zip.getEntry("META-INF/mods.toml") != null) {
                    throw new HotModException(source.getFileName()
                            + " is a regular Forge mod (META-INF/mods.toml). Forge applies mixins and"
                            + " registers blocks/items during launch, so it cannot be injected into a"
                            + " running game. Install it in mods/ and restart, or build it as an"
                            + " Afterburner hot mod with afterburner.mod.json.");
                }
                return null;
            }
        } catch (final IOException e) {
            throw new HotModException("Could not read " + source, e);
        }
    }

    private static String blankTo(final String value, final String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static final class Raw {
        String id;
        String name;
        String version;
        String description;
        String author;
        String entrypoint;
        List<String> requires;
        String side;
    }
}

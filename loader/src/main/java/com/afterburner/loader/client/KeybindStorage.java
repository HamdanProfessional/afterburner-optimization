package com.afterburner.loader.client;

import com.afterburner.loader.api.KeyModifiers;
import com.afterburner.loader.api.KeybindType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class KeybindStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader/Keybinds");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final Map<String, Stored> bindings = new LinkedHashMap<>();

    KeybindStorage() {
        this(FMLPaths.CONFIGDIR.get().resolve("afterburner-keybinds.json"));
    }

    KeybindStorage(final Path path) {
        this.path = path;
        load();
    }

    synchronized Stored get(final String id) {
        return bindings.get(id);
    }

    synchronized void put(final String id, final KeybindType type, final int key,
                          final int modifiers) {
        final Stored stored = new Stored(type, key, modifiers & KeyModifiers.ALL);
        if (!stored.equals(bindings.put(id, stored))) {
            save();
        }
    }

    synchronized void remove(final String id) {
        if (bindings.remove(id) != null) {
            save();
        }
    }

    private void load() {
        if (!Files.isRegularFile(path)) {
            return;
        }
        try {
            final Data data = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Data.class);
            if (data == null || data.bindings == null) {
                return;
            }
            for (final Map.Entry<String, RawStored> entry : data.bindings.entrySet()) {
                final RawStored raw = entry.getValue();
                if (raw == null || raw.key == null) {
                    continue;
                }
                final KeybindType type = parseType(raw.type);
                bindings.put(entry.getKey(),
                        new Stored(type, raw.key, (raw.modifiers == null ? 0 : raw.modifiers) & KeyModifiers.ALL));
            }
            LOGGER.debug("Loaded {} keybind override(s) from {}", bindings.size(), path);
        } catch (final IOException | JsonSyntaxException e) {
            LOGGER.warn("Could not read {}; keybinds will use mod defaults", path, e);
        }
    }

    private void save() {
        final Data data = new Data();
        for (final Map.Entry<String, Stored> entry : bindings.entrySet()) {
            final Stored stored = entry.getValue();
            final RawStored raw = new RawStored();
            raw.type = stored.type().name().toLowerCase(Locale.ROOT);
            raw.key = stored.key();
            raw.modifiers = stored.modifiers();
            data.bindings.put(entry.getKey(), raw);
        }

        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            final Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(data), StandardCharsets.UTF_8);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (final IOException e) {
            LOGGER.warn("Could not save {}", path, e);
        }
    }

    private static KeybindType parseType(final String value) {
        if (value == null) {
            return KeybindType.KEYBOARD;
        }
        try {
            return KeybindType.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            return KeybindType.KEYBOARD;
        }
    }

    record Stored(KeybindType type, int key, int modifiers) {}

    private static final class Data {
        int version = 1;
        Map<String, RawStored> bindings = new LinkedHashMap<>();
    }

    private static final class RawStored {
        String type;
        Integer key;
        Integer modifiers;
    }
}

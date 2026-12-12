package com.afterburner.loader.content;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;

final class SlotAllocations {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Map<String, Map<String, Integer>> pools = new HashMap<>();
    private boolean dirty;
    private boolean loaded;

    static Path file() {
        return FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("slots.json");
    }

    synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        final Path file = file();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            final JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            for (final Map.Entry<String, JsonElement> pool : root.entrySet()) {
                if (!pool.getValue().isJsonObject()) {
                    continue;
                }
                final Map<String, Integer> entries = pools.computeIfAbsent(pool.getKey(), k -> new HashMap<>());
                for (final Map.Entry<String, JsonElement> entry : pool.getValue().getAsJsonObject().entrySet()) {
                    entries.put(entry.getKey(), entry.getValue().getAsInt());
                }
            }
        } catch (final IOException | RuntimeException e) {
            LOGGER.error("Could not read {}; slot assignments start fresh", file, e);
        }
    }

    synchronized void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        final JsonObject root = new JsonObject();
        pools.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(pool -> {
            final JsonObject entries = new JsonObject();
            pool.getValue().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> entries.addProperty(entry.getKey(), entry.getValue()));
            root.add(pool.getKey(), entries);
        });
        final Path file = file();
        try {
            Files.createDirectories(file.getParent());
            final Path tmp = file.resolveSibling("slots.json.tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (final IOException e) {
            try {
                Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
            } catch (final IOException again) {
                LOGGER.error("Could not save {}", file, again);
            }
        }
    }

    synchronized int choose(final String pool, final String hotId, final int size, final IntPredicate isFree) {
        load();
        final Map<String, Integer> entries = pools.computeIfAbsent(pool, k -> new HashMap<>());
        final Integer remembered = entries.get(hotId);
        if (remembered != null && remembered >= 0 && remembered < size && isFree.test(remembered)) {
            return remembered;
        }
        final boolean[] claimed = new boolean[size];
        for (final Map.Entry<String, Integer> entry : entries.entrySet()) {
            final int index = entry.getValue();
            if (index >= 0 && index < size && !entry.getKey().equals(hotId)) {
                claimed[index] = true;
            }
        }
        for (int i = 0; i < size; i++) {
            if (!claimed[i] && isFree.test(i)) {
                remember(entries, hotId, i);
                return i;
            }
        }
        for (int i = 0; i < size; i++) {
            if (isFree.test(i)) {
                String previous = null;
                for (final Map.Entry<String, Integer> entry : entries.entrySet()) {
                    if (entry.getValue() == i) {
                        previous = entry.getKey();
                        break;
                    }
                }
                LOGGER.warn("Slot pool '{}' is full of remembered ids; {} takes over slot {} last used by {}. "
                        + "Worlds that still contain {} will show {} instead. Raise the pool size in {}.",
                        pool, hotId, i, previous, previous, hotId, SlotConfig.file());
                if (previous != null) {
                    entries.remove(previous);
                }
                remember(entries, hotId, i);
                return i;
            }
        }
        return -1;
    }

    private void remember(final Map<String, Integer> entries, final String hotId, final int index) {
        final Integer old = entries.put(hotId, index);
        if (old == null || old != index) {
            dirty = true;
        }
    }
}

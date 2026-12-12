package com.afterburner.loader.content;

import com.afterburner.loader.api.content.BlockKind;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

public final class SlotConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int MAX_POOL = 16384;
    public static final int MAX_FLUIDS = 1024;

    private final Map<BlockKind, Integer> blocks = new EnumMap<>(BlockKind.class);
    private int items;
    private int fluids;
    private int effects;
    private boolean always;

    private SlotConfig() {
        blocks.put(BlockKind.CUBE, 96);
        blocks.put(BlockKind.HORIZONTAL, 32);
        blocks.put(BlockKind.DIRECTIONAL, 16);
        blocks.put(BlockKind.PILLAR, 32);
        blocks.put(BlockKind.SLAB, 16);
        blocks.put(BlockKind.STAIRS, 16);
        blocks.put(BlockKind.PLANT, 32);
        blocks.put(BlockKind.MACHINE, 16);
        items = 192;
        fluids = 8;
        effects = 32;
    }

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("afterburner_loader-slots.json");
    }

    public static SlotConfig load() {
        final SlotConfig config = new SlotConfig();
        final Path file = file();
        if (Files.isRegularFile(file)) {
            try {
                final JsonObject json = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
                if (json != null) {
                    for (final BlockKind kind : BlockKind.values()) {
                        if (json.has(kind.id())) {
                            config.blocks.put(kind, clamp(json.get(kind.id()).getAsInt()));
                        }
                    }
                    if (json.has("items")) {
                        config.items = clamp(json.get("items").getAsInt());
                    }
                    if (json.has("fluids")) {
                        config.fluids = Math.min(MAX_FLUIDS, clamp(json.get("fluids").getAsInt()));
                    }
                    if (json.has("effects")) {
                        config.effects = clamp(json.get("effects").getAsInt());
                    }
                    if (json.has("always")) {
                        config.always = json.get("always").getAsBoolean();
                    }
                }
            } catch (final RuntimeException | IOException e) {
                LOGGER.error("Could not read {}, using default slot pool sizes", file, e);
            }
        }
        config.save();
        return config;
    }

    public void save() {
        final JsonObject json = new JsonObject();
        json.addProperty("_comment", "Afterburner content slot pool sizes. Restart required. The pools are registered "
                + "only when mods/ has hot mods at startup, or when always is true; without them players without "
                + "Afterburner Loader can join. A client needs at least the sizes of the server it joins; joining a "
                + "server with bigger pools raises them here and sets always.");
        json.addProperty("always", always);
        for (final BlockKind kind : BlockKind.values()) {
            json.addProperty(kind.id(), blocks.get(kind));
        }
        json.addProperty("items", items);
        json.addProperty("fluids", fluids);
        json.addProperty("effects", effects);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(json), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            LOGGER.warn("Could not write {}", file(), e);
        }
    }

    public int blocks(final BlockKind kind) {
        return blocks.get(kind);
    }

    public boolean always() {
        return always;
    }

    public SlotConfig withoutPools() {
        final SlotConfig none = new SlotConfig();
        none.blocks.replaceAll((kind, size) -> 0);
        none.items = 0;
        none.fluids = 0;
        none.effects = 0;
        none.always = always;
        return none;
    }

    public void setBlocks(final BlockKind kind, final int size) {
        blocks.put(kind, clamp(size));
    }

    public int items() {
        return items;
    }

    public void setItems(final int size) {
        items = clamp(size);
    }

    public int fluids() {
        return fluids;
    }

    public void setFluids(final int size) {
        fluids = Math.min(MAX_FLUIDS, clamp(size));
    }

    public int effects() {
        return effects;
    }

    public void setEffects(final int size) {
        effects = clamp(size);
    }

    public int size(final String pool) {
        return switch (pool) {
            case "item" -> items;
            case "fluid" -> fluids;
            case "effect" -> effects;
            default -> blocks.get(BlockKind.byId(pool));
        };
    }

    private void setSize(final String pool, final int size) {
        switch (pool) {
            case "item" -> setItems(size);
            case "fluid" -> setFluids(size);
            case "effect" -> setEffects(size);
            default -> setBlocks(BlockKind.byId(pool), size);
        }
    }

    public static int max(final String pool) {
        return pool.equals("fluid") ? MAX_FLUIDS : MAX_POOL;
    }

    public static synchronized int grow(final String pool, final int current) {
        final SlotConfig config = read();
        final int target = Math.max(config.size(pool), Math.min(max(pool), Math.max(current * 2, current + 16)));
        if (target != config.size(pool)) {
            config.setSize(pool, target);
            config.save();
            LOGGER.warn("The '{}' slot pool ran out at {} slots; raised it to {} in {} (applies after a restart)",
                    pool, current, target, file());
        }
        return target;
    }

    public static synchronized boolean raiseTo(final Map<String, Integer> sizes) {
        final SlotConfig config = read();
        boolean fits = true;
        boolean changed = false;
        for (final Map.Entry<String, Integer> entry : sizes.entrySet()) {
            final String pool = entry.getKey();
            final int wanted = entry.getValue();
            if (wanted > max(pool)) {
                fits = false;
            } else if (config.size(pool) < wanted) {
                config.setSize(pool, wanted);
                changed = true;
            }
        }
        if (!config.always) {
            config.always = true;
            changed = true;
        }
        if (changed) {
            config.save();
        }
        return fits;
    }

    public Map<String, Integer> asMap() {
        final Map<String, Integer> out = new java.util.LinkedHashMap<>();
        for (final BlockKind kind : BlockKind.values()) {
            out.put(kind.id(), blocks.get(kind));
        }
        out.put("item", items);
        out.put("fluid", fluids);
        out.put("effect", effects);
        return out;
    }

    public static SlotConfig read() {
        return load();
    }

    private static int clamp(final int value) {
        return Math.max(0, Math.min(MAX_POOL, value));
    }
}

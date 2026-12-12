package com.afterburner.loader.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

public final class IdRewriter {
    private static final Set<String> SKIP_KEYS = Set.of(
            "parent", "group", "translate", "fallback", "text", "function", "functions", "recipes", "loot",
            "random_sequence", "background", "texture", "model", "sprite", "asset_id", "title", "description",
            "__comment", "comment", "keybind", "selector", "nbt", "storage", "sound", "sound_id");
    private static final Set<String> KEYED_MAPS = Set.of("effects", "mob_effects");

    private final UnaryOperator<String> mapper;

    public IdRewriter(final UnaryOperator<String> mapper) {
        this.mapper = mapper;
    }

    public JsonElement rewrite(final JsonElement element) {
        return walk(element, "");
    }

    private JsonElement walk(final JsonElement element, final String key) {
        if (element == null || element.isJsonNull()) {
            return element;
        }
        if (element.isJsonPrimitive()) {
            final JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (!primitive.isString() || SKIP_KEYS.contains(key)) {
                return primitive;
            }
            final String value = primitive.getAsString();
            if (value.isEmpty() || value.charAt(0) == '#' || value.indexOf(' ') >= 0) {
                return primitive;
            }
            final String mapped = mapper.apply(value);
            return mapped == null || mapped.equals(value) ? primitive : new JsonPrimitive(mapped);
        }
        if (element.isJsonArray()) {
            final JsonArray out = new JsonArray();
            for (final JsonElement child : element.getAsJsonArray()) {
                out.add(walk(child, key));
            }
            return out;
        }
        final JsonObject object = element.getAsJsonObject();
        final boolean lootTableEntry = isLootTableReference(object);
        final boolean keyed = KEYED_MAPS.contains(key);
        final JsonObject out = new JsonObject();
        for (final Map.Entry<String, JsonElement> entry : object.entrySet()) {
            final String childKey = entry.getKey();
            final JsonElement value = entry.getValue();
            final String outKey = keyed ? mapKey(childKey) : childKey;
            if (lootTableEntry && (childKey.equals("value") || childKey.equals("name"))) {
                out.add(outKey, value.deepCopy());
            } else {
                out.add(outKey, walk(value, childKey));
            }
        }
        return out;
    }

    private String mapKey(final String key) {
        if (key.isEmpty() || key.charAt(0) == '#') {
            return key;
        }
        final String mapped = mapper.apply(key);
        return mapped == null ? key : mapped;
    }

    private static boolean isLootTableReference(final JsonObject object) {
        final JsonElement type = object.get("type");
        if (type == null || !type.isJsonPrimitive()) {
            return false;
        }
        final String value = type.getAsString();
        return value.equals("minecraft:loot_table") || value.equals("loot_table");
    }
}

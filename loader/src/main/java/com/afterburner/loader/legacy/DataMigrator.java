package com.afterburner.loader.legacy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

final class DataMigrator {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Pattern RECIPE = Pattern.compile("data/([^/]+)/recipes?/(.+)\\.json");
    private static final Pattern ITEM_MODEL = Pattern.compile("assets/([^/]+)/models/item/(.+)\\.json");
    private static final Pattern TAG = Pattern.compile("data/([^/]+)/tags/([^/]+)/.+\\.json");
    private static final Pattern ATLAS = Pattern.compile("assets/[^/]+/atlases/.+\\.json");
    private static final Pattern ARMOR_TEXTURE = Pattern.compile("assets/([^/]+)/textures/models/armor/(.+)_layer_([12])(.*)\\.png");
    private static final Pattern ADVANCEMENT = Pattern.compile("data/[^/]+/advancements?/.+\\.json");
    private static final Pattern LOOT_TABLE = Pattern.compile("data/[^/]+/loot_tables?/.+\\.json");
    private static final Pattern CONDITION_DATA = Pattern.compile("data/[^/]+/(enchantment|predicate)s?/.+\\.json");
    private static final Pattern WORLDGEN_FOLDER = Pattern.compile("data/([^/]+)/(tags/)?worldgen/(configured_feature|configured_carver)/(.*)");
    private static final Map<String, String> WORLDGEN_RENAMED = Map.of("configured_feature", "feature", "configured_carver", "carver");
    private static final Pattern PLACED_FEATURE = Pattern.compile("data/[^/]+/worldgen/placed_feature/.+\\.json");
    private static final Pattern LOOT_MODIFIER = Pattern.compile("data/[^/]+/loot_modifiers/.+\\.json");
    private static final Pattern WORLDGEN_DATA = Pattern.compile("data/[^/]+/worldgen/.+\\.json");
    private static final Pattern DATA_NAMESPACE = Pattern.compile("data/([^/]+)/.*");
    private static final List<String> GAME_NAMESPACES = List.of("minecraft", "neoforge", "forge", "c");
    private static final String VANILLA_TRIM_PALETTES = "trims/color_palettes/";
    private static final List<String> CHEST_BOATS = List.of("oak_chest_boat", "spruce_chest_boat", "birch_chest_boat", "jungle_chest_boat",
            "acacia_chest_boat", "cherry_chest_boat", "dark_oak_chest_boat", "pale_oak_chest_boat", "mangrove_chest_boat", "bamboo_chest_raft");
    static final int MIN_FORMAT = 97;
    static final int MAX_FORMAT = 121;
    private static final String CUSTOM_TYPE = "type";

    private final LegacyReport.Mod mod;

    DataMigrator(final LegacyReport.Mod mod) {
        this.mod = mod;
    }

    byte[] migrate(final String path, final byte[] bytes) {
        try {
            if (path.equals("pack.mcmeta")) {
                return packMeta(bytes);
            }
            final byte[] renamed = (path.startsWith("data/") || path.startsWith("assets/")) && path.endsWith(".json")
                    ? renamedIds(bytes) : bytes;
            if (renamed != bytes) {
                return migrate(path, renamed);
            }
            if (MODEL.matcher(path).matches()) {
                return withoutBuiltinParent(bytes);
            }
            final Matcher recipe = RECIPE.matcher(path);
            if (recipe.matches()) {
                return recipe(bytes);
            }
            final Matcher tag = TAG.matcher(path);
            if (tag.matches()) {
                return tag(bytes, tag.group(1), tag.group(2));
            }
            if (ADVANCEMENT.matcher(path).matches()) {
                return advancement(bytes);
            }
            if (CONDITION_DATA.matcher(path).matches()) {
                return conditionTypes(bytes);
            }
            if (WORLDGEN_DATA.matcher(path).matches()) {
                return worldgenData(bytes);
            }
            if (LOOT_MODIFIER.matcher(path).matches()) {
                return conditionTypes(bytes);
            }
            if (LOOT_TABLE.matcher(path).matches()) {
                return lootTable(bytes);
            }
        } catch (final RuntimeException e) {
            mod.problems.add("could not update " + path + ": " + e.getMessage());
        }
        return bytes;
    }

    private static final Map<String, String> RENAMED_IDS = Map.of("minecraft:chain", "minecraft:iron_chain",
            "minecraft:block/chain", "minecraft:block/iron_chain", "minecraft:item/chain", "minecraft:item/iron_chain");

    private byte[] renamedIds(final byte[] bytes) {
        final String original = new String(bytes, StandardCharsets.UTF_8);
        String text = original;
        for (final Map.Entry<String, String> renamed : RENAMED_IDS.entrySet()) {
            text = text.replace("\"" + renamed.getKey() + "\"", "\"" + renamed.getValue() + "\"");
        }
        if (text.equals(original)) {
            return bytes;
        }
        mod.migrated("renamed ids");
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private void equipmentAssets(final Map<String, byte[]> original, final Map<String, byte[]> out) {
        final Map<String, JsonObject> assets = new java.util.TreeMap<>();
        for (final String path : new java.util.TreeSet<>(original.keySet())) {
            final Matcher texture = ARMOR_TEXTURE.matcher(path);
            if (!texture.matches()) {
                continue;
            }
            final String namespace = texture.group(1);
            final String name = texture.group(2);
            final String suffix = texture.group(4);
            final String definition = "assets/" + namespace + "/equipment/" + name + ".json";
            if (original.containsKey(definition)) {
                continue;
            }
            final String type = texture.group(3).equals("1") ? "humanoid" : "humanoid_leggings";
            out.putIfAbsent("assets/" + namespace + "/textures/entity/equipment/" + type + "/" + name + suffix + ".png", original.get(path));
            final JsonObject layers = assets.computeIfAbsent(definition, d -> new JsonObject());
            if (!layers.has(type)) {
                layers.add(type, new com.google.gson.JsonArray());
            }
            final JsonObject layer = new JsonObject();
            layer.addProperty("texture", namespace + ":" + name + suffix);
            final com.google.gson.JsonArray list = layers.getAsJsonArray(type);
            if (suffix.isEmpty()) {
                final com.google.gson.JsonArray ordered = new com.google.gson.JsonArray();
                ordered.add(layer);
                ordered.addAll(list);
                layers.add(type, ordered);
            } else {
                list.add(layer);
            }
        }
        assets.forEach((definition, layers) -> {
            final JsonObject asset = new JsonObject();
            asset.add("layers", layers);
            out.putIfAbsent(definition, GSON.toJson(asset).getBytes(StandardCharsets.UTF_8));
            mod.migrated("armor textures");
        });
    }

    void addMissing(final Map<String, byte[]> original, final Map<String, byte[]> out) {
        if (!original.containsKey("pack.mcmeta") && (original.keySet().stream().anyMatch(p -> p.startsWith("assets/") || p.startsWith("data/")))) {
            final JsonObject pack = new JsonObject();
            pack.add("pack", packSection(new JsonObject(), "Mod resources"));
            out.put("pack.mcmeta", GSON.toJson(pack).getBytes(StandardCharsets.UTF_8));
            mod.migrated("pack.mcmeta");
        }
        for (final String path : List.copyOf(out.keySet())) {
            if (ATLAS.matcher(path).matches()) {
                try {
                    atlas(path, original, out);
                } catch (final RuntimeException e) {
                    mod.problems.add("could not update " + path + ": " + e.getMessage());
                }
            }
        }
        equipmentAssets(original, out);
        worldgen(out);
        for (final String path : original.keySet()) {
            final Matcher model = ITEM_MODEL.matcher(path);
            if (!model.matches()) {
                continue;
            }
            final String definition = "assets/" + model.group(1) + "/items/" + model.group(2) + ".json";
            if (original.containsKey(definition) || out.containsKey(definition)) {
                continue;
            }
            final JsonObject inner = new JsonObject();
            if (customRendered(original, path)) {
                inner.addProperty("type", "afterburner_legacy:custom_renderer");
                inner.addProperty("base", model.group(1) + ":item/" + model.group(2));
                final JsonObject root = new JsonObject();
                root.add("model", inner);
                out.put(definition, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
                mod.migrated("custom-rendered item");
                continue;
            }
            inner.addProperty("type", "minecraft:model");
            inner.addProperty("model", model.group(1) + ":item/" + model.group(2));
            final JsonObject root = new JsonObject();
            root.add("model", inner);
            out.put(definition, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            mod.migrated("item model");
        }
    }

    private static final String BUILTIN_ENTITY = "builtin/entity";
    private static final Pattern MODEL = Pattern.compile("assets/[^/]+/models/.+\\.json");

    private static boolean customRendered(final Map<String, byte[]> original, final String path) {
        String at = path;
        for (int depth = 0; depth < 8 && at != null; depth++) {
            final byte[] bytes = original.get(at);
            if (bytes == null) {
                return false;
            }
            final String parent;
            try {
                final JsonElement json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                if (!json.isJsonObject() || !json.getAsJsonObject().has("parent")) {
                    return false;
                }
                parent = json.getAsJsonObject().get("parent").getAsString();
            } catch (final RuntimeException e) {
                return false;
            }
            final String id = parent.startsWith("minecraft:") ? parent.substring("minecraft:".length()) : parent;
            if (id.equals(BUILTIN_ENTITY)) {
                return true;
            }
            final int colon = id.indexOf(':');
            at = colon < 0 ? "assets/minecraft/models/" + id + ".json"
                    : "assets/" + id.substring(0, colon) + "/models/" + id.substring(colon + 1) + ".json";
        }
        return false;
    }

    private byte[] withoutBuiltinParent(final byte[] bytes) {
        final String text = new String(bytes, StandardCharsets.UTF_8);
        if (!text.contains(BUILTIN_ENTITY)) {
            return bytes;
        }
        final JsonElement json = JsonParser.parseString(text);
        if (!json.isJsonObject() || !json.getAsJsonObject().has("parent")) {
            return bytes;
        }
        final String parent = json.getAsJsonObject().get("parent").getAsString();
        if (!parent.equals(BUILTIN_ENTITY) && !parent.equals("minecraft:" + BUILTIN_ENTITY)) {
            return bytes;
        }
        json.getAsJsonObject().remove("parent");
        mod.migrated("builtin/entity parent");
        return GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
    }

    private byte[] lootTable(final byte[] bytes) {
        final JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        final boolean air = airEntriesEmptied(root);
        final boolean format = lootShaped(root);
        if (!air && !format) {
            return bytes;
        }
        if (air) {
            mod.migrated("air loot entries");
        }
        if (format) {
            mod.migrated("loot format");
        }
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static boolean lootShaped(final JsonElement element) {
        boolean changed = false;
        if (element.isJsonArray()) {
            for (final JsonElement child : element.getAsJsonArray()) {
                changed |= lootShaped(child);
            }
            return changed;
        }
        if (!element.isJsonObject()) {
            return false;
        }
        final JsonObject object = element.getAsJsonObject();
        for (final String key : List.of("condition", "function")) {
            final JsonElement type = object.get(key);
            if (type != null && type.isJsonPrimitive() && type.getAsJsonPrimitive().isString() && !object.has("type")) {
                object.add("type", object.remove(key));
                changed = true;
            }
        }
        changed |= matchBlock(object);
        changed |= entityPredicates(object);
        final JsonElement conditions = object.get("conditions");
        if (conditions != null && conditions.isJsonArray() && !object.has("condition")) {
            object.remove("conditions");
            final JsonArray terms = conditions.getAsJsonArray();
            if (terms.size() == 1) {
                object.add("condition", terms.get(0));
            } else if (terms.size() > 1) {
                final JsonObject allOf = new JsonObject();
                allOf.addProperty("type", "minecraft:all_of");
                allOf.add("terms", terms);
                object.add("condition", allOf);
            }
            changed = true;
        }
        final JsonElement type = object.get("type");
        final boolean sequence = type != null && type.isJsonPrimitive() && List.of("minecraft:sequence", "sequence").contains(type.getAsString());
        final JsonElement functions = object.get("functions");
        if (functions != null && functions.isJsonArray() && !sequence && !object.has("modifier")) {
            object.add("modifier", object.remove("functions"));
            changed = true;
        }
        for (final Map.Entry<String, JsonElement> child : object.entrySet()) {
            changed |= lootShaped(child.getValue());
        }
        return changed;
    }

    private byte[] worldgenData(final byte[] bytes) {
        final boolean[] changed = {false};
        final JsonElement root = worldgenShaped(JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)), changed);
        if (!changed[0]) {
            return bytes;
        }
        mod.migrated("worldgen data");
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static JsonElement worldgenShaped(final JsonElement element, final boolean[] changed) {
        if (element.isJsonArray()) {
            final JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                array.set(i, worldgenShaped(array.get(i), changed));
            }
            return array;
        }
        if (!element.isJsonObject()) {
            return element;
        }
        final JsonObject object = element.getAsJsonObject();
        final JsonElement name = object.get("Name");
        if (name != null && name.isJsonPrimitive() && object.keySet().stream().allMatch(key -> key.equals("Name") || key.equals("Properties"))) {
            changed[0] = true;
            final JsonElement properties = object.get("Properties");
            if (properties == null || properties.isJsonObject() && properties.getAsJsonObject().size() == 0) {
                return new JsonPrimitive(name.getAsString());
            }
            final JsonObject state = new JsonObject();
            state.add("id", name);
            state.add("properties", properties);
            return state;
        }
        final JsonElement config = object.get("config");
        final JsonElement type = object.get("type");
        if (config != null && config.isJsonObject() && type != null && type.isJsonPrimitive() && object.size() == 2) {
            object.remove("config");
            for (final Map.Entry<String, JsonElement> setting : config.getAsJsonObject().entrySet()) {
                if (!object.has(setting.getKey())) {
                    object.add(setting.getKey(), setting.getValue());
                }
            }
            changed[0] = true;
        }
        for (final String key : List.copyOf(object.keySet())) {
            object.add(key, worldgenShaped(object.get(key), changed));
        }
        return object;
    }

    private static boolean airEntriesEmptied(final JsonElement element) {
        boolean changed = false;
        if (element.isJsonArray()) {
            for (final JsonElement child : element.getAsJsonArray()) {
                changed |= airEntriesEmptied(child);
            }
        } else if (element.isJsonObject()) {
            final JsonObject object = element.getAsJsonObject();
            final JsonElement type = object.get("type");
            final JsonElement name = object.get("name");
            if (type != null && type.isJsonPrimitive() && List.of("minecraft:item", "item").contains(type.getAsString())
                    && name != null && name.isJsonPrimitive() && List.of("minecraft:air", "air").contains(name.getAsString())) {
                object.addProperty("type", "minecraft:empty");
                object.remove("name");
                return true;
            }
            for (final Map.Entry<String, JsonElement> child : object.entrySet()) {
                changed |= airEntriesEmptied(child.getValue());
            }
        }
        return changed;
    }

    private byte[] conditionTypes(final byte[] bytes) {
        final JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!conditionTypesRenamed(root)) {
            return bytes;
        }
        mod.migrated("loot condition keys");
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static boolean matchBlock(final JsonObject condition) {
        final JsonElement type = condition.get("type");
        if (type == null || !type.isJsonPrimitive()
                || !List.of("minecraft:block_state_property", "block_state_property").contains(type.getAsString())) {
            return false;
        }
        condition.addProperty("type", "minecraft:match_block");
        if (condition.has("block") && !condition.has("blocks")) {
            condition.add("blocks", condition.remove("block"));
        }
        if (condition.has("properties") && !condition.has("state")) {
            condition.add("state", condition.remove("properties"));
        }
        return true;
    }

    private static boolean conditionTypesRenamed(final JsonElement element) {
        boolean changed = false;
        if (element.isJsonArray()) {
            for (final JsonElement child : element.getAsJsonArray()) {
                changed |= conditionTypesRenamed(child);
            }
        } else if (element.isJsonObject()) {
            final JsonObject object = element.getAsJsonObject();
            final JsonElement condition = object.get("condition");
            if (condition != null && condition.isJsonPrimitive() && condition.getAsJsonPrimitive().isString() && !object.has("type")) {
                object.add("type", object.remove("condition"));
                changed = true;
            }
            changed |= matchBlock(object);
            changed |= entityPredicates(object);
            for (final Map.Entry<String, JsonElement> child : object.entrySet()) {
                changed |= conditionTypesRenamed(child.getValue());
            }
        }
        return changed;
    }

    private void worldgen(final Map<String, byte[]> out) {
        final java.util.Set<String> own = new java.util.HashSet<>();
        for (final String path : List.copyOf(out.keySet())) {
            final Matcher namespace = DATA_NAMESPACE.matcher(path);
            if (namespace.matches() && !GAME_NAMESPACES.contains(namespace.group(1))) {
                own.add(namespace.group(1));
            }
            final Matcher folder = WORLDGEN_FOLDER.matcher(path);
            if (!folder.matches()) {
                continue;
            }
            final String moved = "data/" + folder.group(1) + "/" + (folder.group(2) == null ? "" : folder.group(2)) + "worldgen/"
                    + WORLDGEN_RENAMED.get(folder.group(3)) + "/" + folder.group(4);
            final byte[] bytes = out.remove(path);
            if (!out.containsKey(moved)) {
                out.put(moved, bytes);
                if (!path.endsWith("/")) {
                    mod.migrated("worldgen folder");
                }
            }
        }
        for (final String path : List.copyOf(out.keySet())) {
            if (!PLACED_FEATURE.matcher(path).matches()) {
                continue;
            }
            try {
                final JsonElement root = JsonParser.parseString(new String(out.get(path), StandardCharsets.UTF_8));
                if (!root.isJsonObject() || !root.getAsJsonObject().has("placement") || !root.getAsJsonObject().get("placement").isJsonArray()) {
                    continue;
                }
                final JsonArray placement = root.getAsJsonObject().getAsJsonArray("placement");
                final JsonArray kept = new JsonArray();
                for (final JsonElement modifier : placement) {
                    final JsonElement type = modifier.isJsonObject() ? modifier.getAsJsonObject().get("type") : null;
                    final String id = type != null && type.isJsonPrimitive() ? type.getAsString() : "";
                    final int colon = id.indexOf(':');
                    if (colon > 0 && own.contains(id.substring(0, colon))) {
                        continue;
                    }
                    kept.add(modifier);
                }
                if (kept.size() != placement.size()) {
                    root.getAsJsonObject().add("placement", kept);
                    out.put(path, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
                    mod.migrated("placement modifiers of its own");
                }
            } catch (final RuntimeException e) {
                mod.problems.add("could not update " + path + ": " + e.getMessage());
            }
        }
    }

    private byte[] advancement(final byte[] bytes) {
        final JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!root.isJsonObject() || !root.getAsJsonObject().has("criteria") || !root.getAsJsonObject().get("criteria").isJsonObject()) {
            return bytes;
        }
        boolean changed = false;
        for (final Map.Entry<String, JsonElement> criterion : root.getAsJsonObject().getAsJsonObject("criteria").entrySet()) {
            if (!criterion.getValue().isJsonObject()) {
                continue;
            }
            final JsonObject object = criterion.getValue().getAsJsonObject();
            if (!object.has("conditions") || !object.get("conditions").isJsonObject()) {
                continue;
            }
            final JsonElement trigger = object.get("trigger");
            final String name = trigger == null || !trigger.isJsonPrimitive() ? "" : trigger.getAsString().replace("minecraft:", "");
            final JsonObject conditions = object.getAsJsonObject("conditions");
            final String oldRecipes = name.equals("recipe_unlocked") ? "recipe"
                    : name.equals("recipe_crafted") || name.equals("crafter_recipe_crafted") ? "recipe_id" : null;
            if (oldRecipes != null && conditions.has(oldRecipes) && !conditions.has("recipes")) {
                conditions.add("recipes", conditions.remove(oldRecipes));
                changed = true;
            }
            final JsonElement recipes = oldRecipes == null ? null : conditions.get("recipes");
            final JsonElement current = recipes == null ? null : recipeIds(recipes);
            if (current != null) {
                conditions.add("recipes", current);
                changed = true;
            }
            for (final String key : List.copyOf(conditions.keySet())) {
                final JsonElement value = conditions.get(key);
                if (CONTEXT_PREDICATES.contains(key) && (value.isJsonArray() || !key.equals("location"))) {
                    final JsonElement condition = contextPredicate(value);
                    if (condition != value) {
                        if (condition == null) {
                            conditions.remove(key);
                        } else {
                            conditions.add(key, condition);
                        }
                        changed = true;
                    }
                } else if (key.equals("victims") && value.isJsonArray()) {
                    final JsonArray victims = new JsonArray();
                    for (final JsonElement victim : value.getAsJsonArray()) {
                        final JsonElement condition = contextPredicate(victim);
                        victims.add(condition == null ? alwaysTrue() : condition);
                    }
                    conditions.add(key, victims);
                    changed = true;
                } else if (key.equals("killing_blow")) {
                    changed |= damageSourceEntities(value);
                } else if (key.equals("damage") && value.isJsonObject()) {
                    changed |= damageSourceEntities(value);
                    final JsonElement source = value.getAsJsonObject().get("type");
                    changed |= source != null && damageSourceEntities(source);
                }
            }
        }
        if (!changed) {
            return bytes;
        }
        mod.migrated("advancement");
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static final Map<String, List<String>> REMOVED_RECIPES = Map.ofEntries(
            Map.entry("minecraft:armor_dye", List.of("minecraft:leather_helmet_dyed", "minecraft:leather_chestplate_dyed", "minecraft:leather_leggings_dyed", "minecraft:leather_boots_dyed", "minecraft:leather_horse_armor_dyed", "minecraft:wolf_armor_dyed")),
            Map.entry("minecraft:banner_duplicate", List.of("minecraft:white_banner_duplicate", "minecraft:orange_banner_duplicate", "minecraft:magenta_banner_duplicate", "minecraft:light_blue_banner_duplicate", "minecraft:yellow_banner_duplicate", "minecraft:lime_banner_duplicate", "minecraft:pink_banner_duplicate", "minecraft:gray_banner_duplicate", "minecraft:light_gray_banner_duplicate", "minecraft:cyan_banner_duplicate", "minecraft:purple_banner_duplicate", "minecraft:blue_banner_duplicate", "minecraft:brown_banner_duplicate", "minecraft:green_banner_duplicate", "minecraft:red_banner_duplicate", "minecraft:black_banner_duplicate")),
            Map.entry("minecraft:shulker_box_coloring", List.of("minecraft:white_shulker_box", "minecraft:orange_shulker_box", "minecraft:magenta_shulker_box", "minecraft:light_blue_shulker_box", "minecraft:yellow_shulker_box", "minecraft:lime_shulker_box", "minecraft:pink_shulker_box", "minecraft:gray_shulker_box", "minecraft:light_gray_shulker_box", "minecraft:cyan_shulker_box", "minecraft:purple_shulker_box", "minecraft:blue_shulker_box", "minecraft:brown_shulker_box", "minecraft:green_shulker_box", "minecraft:red_shulker_box", "minecraft:black_shulker_box")),
            Map.entry("minecraft:suspicious_stew", List.of("minecraft:suspicious_stew_from_allium", "minecraft:suspicious_stew_from_azure_bluet", "minecraft:suspicious_stew_from_blue_orchid", "minecraft:suspicious_stew_from_closed_eyeblossom", "minecraft:suspicious_stew_from_cornflower", "minecraft:suspicious_stew_from_dandelion", "minecraft:suspicious_stew_from_golden_dandelion", "minecraft:suspicious_stew_from_lily_of_the_valley", "minecraft:suspicious_stew_from_open_eyeblossom", "minecraft:suspicious_stew_from_orange_tulip", "minecraft:suspicious_stew_from_oxeye_daisy", "minecraft:suspicious_stew_from_pink_tulip", "minecraft:suspicious_stew_from_poppy", "minecraft:suspicious_stew_from_red_tulip", "minecraft:suspicious_stew_from_torchflower", "minecraft:suspicious_stew_from_white_tulip", "minecraft:suspicious_stew_from_wither_rose")),
            Map.entry("minecraft:chain", List.of("minecraft:iron_chain")),
            Map.entry("minecraft:chiseled_stone_bricks_stone_from_stonecutting", List.of("minecraft:chiseled_stone_bricks_from_stone_stonecutting")),
            Map.entry("minecraft:quartz_slab_from_stonecutting", List.of("minecraft:quartz_slab_from_quartz_block_stonecutting")),
            Map.entry("minecraft:stone_brick_walls_from_stone_stonecutting", List.of("minecraft:stone_brick_wall_from_stone_stonecutting")),
            Map.entry("minecraft:prismarine_brick_slab_from_prismarine_stonecutting", List.of("minecraft:prismarine_brick_slab_from_prismarine_bricks_stonecutting")),
            Map.entry("minecraft:prismarine_brick_stairs_from_prismarine_stonecutting", List.of("minecraft:prismarine_brick_stairs_from_prismarine_bricks_stonecutting")),
            Map.entry("minecraft:end_stone_brick_slab_from_end_stone_brick_stonecutting", List.of("minecraft:end_stone_brick_slab_from_end_stone_bricks_stonecutting")),
            Map.entry("minecraft:mossy_stone_brick_slab_from_mossy_stone_brick_stonecutting", List.of("minecraft:mossy_stone_brick_slab_from_mossy_stone_bricks_stonecutting")),
            Map.entry("minecraft:end_stone_brick_stairs_from_end_stone_brick_stonecutting", List.of("minecraft:end_stone_brick_stairs_from_end_stone_bricks_stonecutting")),
            Map.entry("minecraft:mossy_stone_brick_stairs_from_mossy_stone_brick_stonecutting", List.of("minecraft:mossy_stone_brick_stairs_from_mossy_stone_bricks_stonecutting")),
            Map.entry("minecraft:end_stone_brick_wall_from_end_stone_brick_stonecutting", List.of("minecraft:end_stone_brick_wall_from_end_stone_bricks_stonecutting")),
            Map.entry("minecraft:mossy_stone_brick_wall_from_mossy_stone_brick_stonecutting", List.of("minecraft:mossy_stone_brick_wall_from_mossy_stone_bricks_stonecutting")));

    private static JsonElement recipeIds(final JsonElement recipes) {
        final List<JsonElement> ids = new java.util.ArrayList<>();
        if (recipes.isJsonArray()) {
            recipes.getAsJsonArray().forEach(ids::add);
        } else if (recipes.isJsonPrimitive()) {
            ids.add(recipes);
        } else {
            return null;
        }
        boolean changed = false;
        final JsonArray mapped = new JsonArray();
        for (final JsonElement id : ids) {
            final String name = id.isJsonPrimitive() ? id.getAsString() : "";
            final List<String> current = REMOVED_RECIPES.get(name.contains(":") ? name : "minecraft:" + name);
            if (current == null) {
                mapped.add(id);
            } else {
                current.forEach(mapped::add);
                changed = true;
            }
        }
        if (!changed) {
            return null;
        }
        return mapped.size() == 1 ? mapped.get(0) : mapped;
    }

    private static final java.util.Set<String> CONTEXT_PREDICATES = java.util.Set.of("player", "entity", "parent", "partner",
            "child", "zombie", "villager", "lightning", "bystander", "projectile", "source", "cause", "location");
    private static final java.util.Set<String> CONDITION_TYPES = java.util.Set.of("entity_properties", "all_of", "any_of",
            "inverted", "location_check", "match_block", "reference", "entity_scores", "killed_by_player", "random_chance",
            "random_chance_with_enchanted_bonus", "time_check", "value_check", "weather_check", "damage_source_properties",
            "match_tool", "survives_explosion", "table_bonus", "enchantment_active_check");

    private static JsonElement contextPredicate(final JsonElement value) {
        if (value.isJsonArray()) {
            final JsonArray terms = value.getAsJsonArray();
            conditionTypesRenamed(terms);
            if (terms.isEmpty()) {
                return null;
            }
            if (terms.size() == 1) {
                return terms.get(0);
            }
            final JsonObject allOf = new JsonObject();
            allOf.addProperty("type", "minecraft:all_of");
            allOf.add("terms", terms);
            return allOf;
        }
        if (!value.isJsonObject()) {
            return value;
        }
        final JsonObject predicate = value.getAsJsonObject();
        if (predicate.has("condition")) {
            conditionTypesRenamed(predicate);
            return predicate;
        }
        final JsonElement type = predicate.get("type");
        if (type != null && type.isJsonPrimitive() && CONDITION_TYPES.contains(type.getAsString().replace("minecraft:", ""))) {
            return value;
        }
        if (predicate.size() == 0) {
            return null;
        }
        entityPredicate(predicate);
        final JsonObject condition = new JsonObject();
        condition.addProperty("type", "minecraft:entity_properties");
        condition.addProperty("entity", "this");
        condition.add("predicate", predicate);
        return condition;
    }

    private static JsonObject alwaysTrue() {
        final JsonObject allOf = new JsonObject();
        allOf.addProperty("type", "minecraft:all_of");
        allOf.add("terms", new JsonArray());
        return allOf;
    }

    private static boolean entityPredicate(final JsonElement element) {
        if (!element.isJsonObject()) {
            return false;
        }
        final JsonObject predicate = element.getAsJsonObject();
        boolean changed = false;
        if (predicate.has("type") && !predicate.has("entity_type")) {
            predicate.add("entity_type", predicate.remove("type"));
            changed = true;
        }
        for (final String key : List.of("vehicle", "passenger", "targeted_entity")) {
            final JsonElement nested = predicate.get(key);
            changed |= nested != null && entityPredicate(nested);
        }
        return changed;
    }

    private static boolean damageSourceEntities(final JsonElement element) {
        if (!element.isJsonObject()) {
            return false;
        }
        boolean changed = false;
        for (final String key : List.of("source_entity", "direct_entity")) {
            final JsonElement nested = element.getAsJsonObject().get(key);
            changed |= nested != null && entityPredicate(nested);
        }
        return changed;
    }

    private static boolean entityPredicates(final JsonObject condition) {
        final JsonElement type = condition.get("type");
        if (type == null || !type.isJsonPrimitive()) {
            return false;
        }
        final JsonElement predicate = condition.get("predicate");
        if (predicate == null) {
            return false;
        }
        return switch (type.getAsString().replace("minecraft:", "")) {
            case "entity_properties" -> entityPredicate(predicate);
            case "damage_source_properties" -> damageSourceEntities(predicate);
            default -> false;
        };
    }

    private void atlas(final String path, final Map<String, byte[]> original, final Map<String, byte[]> out) {
        final JsonObject root = JsonParser.parseString(new String(out.get(path), StandardCharsets.UTF_8)).getAsJsonObject();
        if (!root.has("sources") || !root.get("sources").isJsonArray()) {
            return;
        }
        boolean changed = false;
        for (final JsonElement element : root.getAsJsonArray("sources")) {
            if (!element.isJsonObject()) {
                continue;
            }
            final JsonObject source = element.getAsJsonObject();
            final String type = source.has("type") ? source.get("type").getAsString() : "";
            if (!type.equals("paletted_permutations") && !type.equals("minecraft:paletted_permutations")) {
                continue;
            }
            if (source.has("palette_key") && source.get("palette_key").isJsonPrimitive()) {
                final String key = source.get("palette_key").getAsString();
                final String moved = palette(key, original, out);
                if (!moved.equals(key)) {
                    source.addProperty("palette_key", moved);
                    changed = true;
                }
            }
            if (source.has("permutations") && source.get("permutations").isJsonObject()) {
                final JsonObject permutations = source.getAsJsonObject("permutations");
                for (final String name : List.copyOf(permutations.keySet())) {
                    if (!permutations.get(name).isJsonPrimitive()) {
                        continue;
                    }
                    final String id = permutations.get(name).getAsString();
                    final String moved = palette(id, original, out);
                    if (!moved.equals(id)) {
                        permutations.addProperty(name, moved);
                        changed = true;
                    }
                }
            }
        }
        if (changed) {
            out.put(path, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            mod.migrated("atlas palettes");
        }
    }

    private static String palette(final String id, final Map<String, byte[]> original, final Map<String, byte[]> out) {
        final int colon = id.indexOf(':');
        final String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
        final String name = colon < 0 ? id : id.substring(colon + 1);
        final byte[] own = original.get("assets/" + namespace + "/textures/" + name + ".png");
        if (own != null) {
            out.putIfAbsent("assets/" + namespace + "/textures/palettes/" + name + ".png", own);
            return id;
        }
        if (namespace.equals("minecraft") && name.startsWith(VANILLA_TRIM_PALETTES)) {
            final String material = name.substring(VANILLA_TRIM_PALETTES.length());
            return "minecraft:" + (material.equals("trim_palette") ? "trim_base" : "trim/" + material);
        }
        return id;
    }

    private byte[] packMeta(final byte[] bytes) {
        final JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        final JsonObject pack = root.has("pack") && root.get("pack").isJsonObject() ? root.getAsJsonObject("pack") : new JsonObject();
        root.add("pack", packSection(pack, "Mod resources"));
        root.remove("overlays");
        mod.migrated("pack.mcmeta");
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static JsonObject packSection(final JsonObject pack, final String fallbackDescription) {
        if (!pack.has("description")) {
            pack.addProperty("description", fallbackDescription);
        }
        pack.remove("pack_format");
        pack.remove("supported_formats");
        pack.addProperty("min_format", MIN_FORMAT);
        pack.addProperty("max_format", MAX_FORMAT);
        return pack;
    }

    private byte[] recipe(final byte[] bytes) {
        final JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) {
            return bytes;
        }
        final JsonObject recipe = parsed.getAsJsonObject();
        boolean changed = false;
        for (final String key : new String[] {"ingredient", "base", "addition", "template"}) {
            if (recipe.has(key)) {
                final JsonElement updated = ingredient(recipe.get(key));
                if (!updated.equals(recipe.get(key))) {
                    recipe.add(key, updated);
                    changed = true;
                }
            }
        }
        if (recipe.has("ingredients") && recipe.get("ingredients").isJsonArray()) {
            final JsonArray list = new JsonArray();
            for (final JsonElement element : recipe.getAsJsonArray("ingredients")) {
                list.add(ingredient(element));
            }
            if (!list.equals(recipe.get("ingredients"))) {
                recipe.add("ingredients", list);
                changed = true;
            }
        }
        if (recipe.has("key") && recipe.get("key").isJsonObject()) {
            final JsonObject keys = recipe.getAsJsonObject("key");
            for (final String symbol : keys.keySet()) {
                final JsonElement updated = ingredient(keys.get(symbol));
                if (!updated.equals(keys.get(symbol))) {
                    keys.add(symbol, updated);
                    changed = true;
                }
            }
        }
        final String type = recipe.has("type") && recipe.get("type").isJsonPrimitive() ? recipe.get("type").getAsString() : "";
        if (type.contains(":") && !type.startsWith("minecraft:")) {
            changed |= nestedIngredients(recipe);
        }
        changed |= textComponents(recipe);
        if (recipe.has("result") && recipe.get("result").isJsonObject()) {
            final JsonObject result = recipe.getAsJsonObject("result");
            if (result.has("item") && result.get("item").isJsonPrimitive() && !result.has("id")) {
                result.add("id", result.remove("item"));
                changed = true;
            }
        } else if (recipe.has("result") && recipe.get("result").isJsonPrimitive()) {
            final JsonObject result = new JsonObject();
            result.add("id", recipe.get("result"));
            recipe.add("result", result);
            changed = true;
        }
        if (!changed) {
            return bytes;
        }
        mod.migrated("recipe");
        return GSON.toJson(recipe).getBytes(StandardCharsets.UTF_8);
    }

    private byte[] tag(final byte[] bytes, final String namespace, final String registry) {
        final JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("values") || !parsed.getAsJsonObject().get("values").isJsonArray()) {
            return bytes;
        }
        final JsonObject tag = parsed.getAsJsonObject();
        final JsonArray values = new JsonArray();
        boolean changed = false;
        for (final JsonElement value : tag.getAsJsonArray("values")) {
            if (!value.isJsonPrimitive()) {
                values.add(value);
                continue;
            }
            final String entry = value.getAsString();
            final List<String> renamed = registry.equals("entity_type") ? switch (entry) {
                case "minecraft:boat" -> List.of("#minecraft:boat");
                case "minecraft:chest_boat" -> CHEST_BOATS.stream().map(name -> "minecraft:" + name).toList();
                default -> List.of(entry);
            } : List.of(entry);
            for (final String id : renamed) {
                final String plain = id.startsWith("#") ? id.substring(1) : id;
                final boolean own = plain.indexOf(':') < 0 ? namespace.equals("minecraft") : plain.startsWith(namespace + ":");
                if (own && id.equals(entry)) {
                    values.add(value);
                    continue;
                }
                final JsonObject optional = new JsonObject();
                optional.addProperty("id", id);
                optional.addProperty("required", false);
                values.add(optional);
                changed = true;
            }
        }
        if (!changed) {
            return bytes;
        }
        tag.add("values", values);
        mod.migrated("tag");
        return GSON.toJson(tag).getBytes(StandardCharsets.UTF_8);
    }

    private static boolean nestedIngredients(final JsonElement element) {
        boolean changed = false;
        if (element.isJsonObject()) {
            final JsonObject object = element.getAsJsonObject();
            for (final String key : List.copyOf(object.keySet())) {
                final JsonElement value = object.get(key);
                if (isLegacyIngredient(value) || key.equals("ingredient") && isAlternatives(value)) {
                    object.add(key, ingredient(value));
                    changed = true;
                } else {
                    changed |= nestedIngredients(value);
                }
            }
        } else if (element.isJsonArray()) {
            final JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                if (isLegacyIngredient(array.get(i)) || isAlternatives(array.get(i))) {
                    array.set(i, ingredient(array.get(i)));
                    changed = true;
                } else {
                    changed |= nestedIngredients(array.get(i));
                }
            }
        }
        return changed;
    }

    private static boolean textComponents(final JsonElement element) {
        boolean changed = false;
        if (element.isJsonObject()) {
            final JsonObject object = element.getAsJsonObject();
            for (final String key : List.copyOf(object.keySet())) {
                final JsonElement value = object.get(key);
                if (key.equals("components") && value.isJsonObject()) {
                    final JsonObject components = value.getAsJsonObject();
                    for (final String name : new String[] {"minecraft:custom_name", "minecraft:item_name"}) {
                        final JsonElement text = components.has(name) ? textJson(components.get(name)) : null;
                        if (text != null) {
                            components.add(name, text);
                            changed = true;
                        }
                    }
                    if (components.has("minecraft:lore") && components.get("minecraft:lore").isJsonArray()) {
                        final JsonArray lore = components.getAsJsonArray("minecraft:lore");
                        for (int i = 0; i < lore.size(); i++) {
                            final JsonElement text = textJson(lore.get(i));
                            if (text != null) {
                                lore.set(i, text);
                                changed = true;
                            }
                        }
                    }
                }
                changed |= textComponents(value);
            }
        } else if (element.isJsonArray()) {
            for (final JsonElement child : element.getAsJsonArray()) {
                changed |= textComponents(child);
            }
        }
        return changed;
    }

    private static JsonElement textJson(final JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            return null;
        }
        final String text = value.getAsString().strip();
        if (!(text.startsWith("{") && text.endsWith("}")) && !(text.startsWith("[") && text.endsWith("]"))
                && !(text.startsWith("\"") && text.endsWith("\""))) {
            return null;
        }
        try {
            return JsonParser.parseString(text);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private static boolean isAlternatives(final JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
            return false;
        }
        for (final JsonElement child : element.getAsJsonArray()) {
            if (!isLegacyIngredient(child)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLegacyIngredient(final JsonElement element) {
        if (!element.isJsonObject() || element.getAsJsonObject().size() != 1) {
            return false;
        }
        final JsonObject object = element.getAsJsonObject();
        final String key = object.keySet().iterator().next();
        return (key.equals("item") || key.equals("tag")) && object.get(key).isJsonPrimitive();
    }

    static JsonElement ingredient(final JsonElement element) {
        if (element.isJsonObject()) {
            final JsonObject object = element.getAsJsonObject().deepCopy();
            if (object.has(CUSTOM_TYPE)) {
                if (object.has("children") && object.get("children").isJsonArray()) {
                    final JsonArray children = new JsonArray();
                    for (final JsonElement child : object.getAsJsonArray("children")) {
                        children.add(ingredient(child));
                    }
                    object.add("children", children);
                }
                for (final String key : new String[] {"base", "subtracted"}) {
                    if (object.has(key)) {
                        object.add(key, ingredient(object.get(key)));
                    }
                }
                return object;
            }
            if (object.has("item") && object.get("item").isJsonPrimitive()) {
                return new JsonPrimitive(object.get("item").getAsString());
            }
            if (object.has("tag") && object.get("tag").isJsonPrimitive()) {
                return new JsonPrimitive("#" + object.get("tag").getAsString());
            }
            return object;
        }
        if (element.isJsonArray()) {
            final JsonArray converted = new JsonArray();
            boolean tags = false;
            for (final JsonElement child : element.getAsJsonArray()) {
                final JsonElement c = ingredient(child);
                tags |= !c.isJsonPrimitive() || c.getAsString().startsWith("#");
                converted.add(c);
            }
            if (converted.size() == 1) {
                return converted.get(0);
            }
            if (!tags) {
                return converted;
            }
            final JsonObject compound = new JsonObject();
            compound.addProperty(CUSTOM_TYPE, "forge:compound");
            compound.add("children", converted);
            return compound;
        }
        return element;
    }
}

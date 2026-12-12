package com.afterburner.loader.pack;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.content.BlockSlot;
import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.Contributions;
import com.afterburner.loader.content.FluidSlot;
import com.afterburner.loader.content.ItemSlot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class DataGenerator {
    private final PackOutput out = new PackOutput();
    private final IdRewriter rewriter;
    private final Map<String, Set<JsonElement>> tags = new LinkedHashMap<>();

    private DataGenerator(final IdRewriter rewriter) {
        this.rewriter = rewriter;
    }

    static PackOutput generate(final PackOutput hotData, final Collection<Contributions> contributions,
                               final String description) {
        final ContentManager manager = ContentManager.get();
        final DataGenerator generator = new DataGenerator(new IdRewriter(manager::rewrite));
        generator.run(hotData, contributions, description);
        return generator.out;
    }

    private void run(final PackOutput hotData, final Collection<Contributions> contributions, final String description) {
        out.json("pack.mcmeta", PackMeta.json(description, PackMeta.DATA_FORMAT));
        for (final BlockSlot slot : ContentRegistration.blockSlots()) {
            if (slot.isBound() && slot.spec() != null) {
                block(slot);
            }
        }
        for (final ItemSlot slot : ContentRegistration.itemSlots()) {
            if (slot.isBound() && slot.spec() != null) {
                item(slot.id(), slot.spec());
            }
        }
        for (final FluidSlot slot : ContentRegistration.fluidSlots()) {
            if (slot.isBound() && slot.bucket().isBound() && slot.bucket().spec() != null) {
                itemTags(slot.bucket().id(), slot.bucket().spec().tags);
            }
        }
        hotFiles(hotData);
        for (final Contributions contribution : contributions) {
            contributed(contribution);
        }
        writeTags();
    }

    private void tag(final String registry, final String tagId, final JsonElement value) {
        final Identifier id = Identifier.tryParse(tagId.startsWith("#") ? tagId.substring(1) : tagId);
        if (id == null) {
            AfterburnerLoader.LOGGER.warn("Ignoring invalid tag id '{}'", tagId);
            return;
        }
        tags.computeIfAbsent("data/" + id.getNamespace() + "/tags/" + registry + "/" + id.getPath() + ".json",
                path -> new LinkedHashSet<>()).add(value);
    }

    private void tag(final String registry, final String tagId, final Identifier slotId) {
        final JsonObject entry = new JsonObject();
        entry.addProperty("id", slotId.toString());
        entry.addProperty("required", false);
        tag(registry, tagId, entry);
    }

    private void optionalTag(final String registry, final String tagId, final String value) {
        final JsonObject entry = new JsonObject();
        entry.addProperty("id", value.startsWith("#") ? value : ContentManager.get().rewrite(value));
        entry.addProperty("required", false);
        tag(registry, tagId, entry);
    }

    private void writeTags() {
        tags.forEach((path, values) -> {
            final JsonObject json = new JsonObject();
            final JsonArray array = new JsonArray();
            values.forEach(array::add);
            json.add("values", array);
            out.mergeJson(path, json);
        });
    }

    private void itemTags(final Identifier slotId, final List<String> specTags) {
        if (specTags == null) {
            return;
        }
        for (final String tagId : specTags) {
            if (tagId != null && !tagId.isBlank()) {
                tag("item", tagId.trim(), slotId);
            }
        }
    }

    private void block(final BlockSlot slot) {
        final BlockSpec spec = slot.spec();
        final Identifier id = slot.id();

        final String tool = spec.tool == null ? "" : spec.tool.toLowerCase(Locale.ROOT);
        switch (tool) {
            case "pickaxe", "axe", "shovel", "hoe" -> tag("block", "minecraft:mineable/" + tool, id);
            case "sword" -> tag("block", "minecraft:sword_efficient", id);
            default -> {
            }
        }
        switch (spec.toolTier == null ? "" : spec.toolTier.toLowerCase(Locale.ROOT)) {
            case "stone", "copper" -> tag("block", "minecraft:needs_stone_tool", id);
            case "iron" -> tag("block", "minecraft:needs_iron_tool", id);
            case "diamond" -> tag("block", "minecraft:needs_diamond_tool", id);
            case "netherite" -> {
                tag("block", "minecraft:needs_diamond_tool", id);
                tag("block", "minecraft:incorrect_for_diamond_tool", id);
            }
            default -> {
            }
        }
        if (slot.kind() == BlockKind.SLAB) {
            tag("block", "minecraft:slabs", id);
        } else if (slot.kind() == BlockKind.STAIRS) {
            tag("block", "minecraft:stairs", id);
        }
        if (spec.tags != null) {
            for (final String tagId : spec.tags) {
                if (tagId != null && !tagId.isBlank()) {
                    tag("block", tagId.trim(), id);
                }
            }
        }
        if (spec.hasItem) {
            final ItemSpec itemSpec = slot.item().isBound() ? slot.item().spec() : spec.item;
            if (itemSpec != null) {
                itemTags(id, itemSpec.tags);
            }
            if (slot.kind() == BlockKind.SLAB) {
                tag("item", "minecraft:slabs", id);
            } else if (slot.kind() == BlockKind.STAIRS) {
                tag("item", "minecraft:stairs", id);
            }
        }
        lootTable(slot);
    }

    private void lootTable(final BlockSlot slot) {
        final BlockSpec spec = slot.spec();
        final String drops = spec.drops == null ? "self" : spec.drops.toLowerCase(Locale.ROOT);
        if (drops.equals("none") || drops.equals("table")) {
            return;
        }
        final Identifier hot = slot.hotId();
        final String tablePath = "data/" + hot.getNamespace() + "/loot_table/blocks/" + hot.getPath() + ".json";
        final JsonObject table = new JsonObject();
        table.addProperty("type", "minecraft:block");
        final JsonArray pools = new JsonArray();
        final String self = slot.id().toString();
        final String dropItem = spec.dropItem == null || spec.dropItem.isBlank() ? null
                : ContentManager.get().rewrite(spec.dropItem.trim());

        if (drops.equals("item") && dropItem != null) {
            final JsonObject drop = itemEntry(dropItem);
            final JsonArray functions = new JsonArray();
            final int min = Math.max(0, spec.dropMin);
            final int max = Math.max(min, spec.dropMax);
            if (min != max) {
                final JsonObject count = new JsonObject();
                count.addProperty("type", "minecraft:uniform");
                count.addProperty("min", min);
                count.addProperty("max", max);
                functions.add(setCount(count, null));
            } else if (min != 1) {
                functions.add(setCount(new com.google.gson.JsonPrimitive(min), null));
            }
            if (spec.fortune) {
                final JsonObject bonus = new JsonObject();
                bonus.addProperty("type", "minecraft:apply_bonus");
                bonus.addProperty("enchantment", "minecraft:fortune");
                if (max > 1) {
                    bonus.addProperty("formula", "minecraft:uniform_bonus_count");
                    final JsonObject parameters = new JsonObject();
                    parameters.addProperty("bonusMultiplier", 1);
                    bonus.add("parameters", parameters);
                } else {
                    bonus.addProperty("formula", "minecraft:ore_drops");
                }
                functions.add(bonus);
            }
            functions.add(type("minecraft:explosion_decay"));
            drop.add("modifier", functions);

            final JsonObject entry;
            if (spec.silkTouch && spec.hasItem) {
                final JsonObject silk = itemEntry(self);
                silk.addProperty("condition", "minecraft:tool/can_silk_touch");
                entry = type("minecraft:alternatives");
                final JsonArray children = new JsonArray();
                children.add(silk);
                children.add(drop);
                entry.add("children", children);
            } else {
                entry = drop;
            }
            pools.add(pool(entry, false));
        } else if (spec.hasItem) {
            final JsonObject entry = itemEntry(self);
            if (slot.kind() == BlockKind.SLAB) {
                final JsonObject state = new JsonObject();
                state.addProperty("type", "double");
                final JsonObject condition = type("minecraft:match_block");
                condition.addProperty("blocks", self);
                condition.add("state", state);
                final JsonArray functions = new JsonArray();
                functions.add(setCount(new com.google.gson.JsonPrimitive(2), condition));
                functions.add(type("minecraft:explosion_decay"));
                entry.add("modifier", functions);
                pools.add(pool(entry, false));
            } else {
                pools.add(pool(entry, true));
            }
        }
        table.add("pools", pools);
        table.addProperty("random_sequence", hot.getNamespace() + ":blocks/" + hot.getPath());
        out.json(tablePath, table);
    }

    private static JsonObject type(final String type) {
        final JsonObject object = new JsonObject();
        object.addProperty("type", type);
        return object;
    }

    private static JsonObject itemEntry(final String item) {
        final JsonObject entry = type("minecraft:item");
        entry.addProperty("name", item);
        return entry;
    }

    private static JsonObject setCount(final JsonElement count, final JsonObject condition) {
        final JsonObject function = type("minecraft:set_count");
        function.add("count", count);
        if (condition != null) {
            function.add("condition", condition);
        }
        return function;
    }

    private static JsonObject pool(final JsonObject entry, final boolean survivesExplosion) {
        final JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1);
        final JsonArray entries = new JsonArray();
        entries.add(entry);
        pool.add("entries", entries);
        if (survivesExplosion) {
            pool.add("condition", type("minecraft:survives_explosion"));
        }
        return pool;
    }

    private void item(final Identifier id, final ItemSpec spec) {
        itemTags(id, spec.tags);
        if (spec.tool != null) {
            final String type = spec.tool.type == null ? "" : spec.tool.type.toLowerCase(Locale.ROOT);
            switch (type) {
                case "sword" -> tag("item", "minecraft:swords", id);
                case "pickaxe" -> tag("item", "minecraft:pickaxes", id);
                case "axe" -> tag("item", "minecraft:axes", id);
                case "shovel" -> tag("item", "minecraft:shovels", id);
                case "hoe" -> tag("item", "minecraft:hoes", id);
                case "spear" -> tag("item", "minecraft:spears", id);
                case "mace" -> {
                    tag("item", "minecraft:enchantable/mace", id);
                    tag("item", "minecraft:enchantable/weapon", id);
                    tag("item", "minecraft:enchantable/fire_aspect", id);
                    tag("item", "minecraft:enchantable/durability", id);
                }
                case "multitool" -> {
                    tag("item", "minecraft:pickaxes", id);
                    tag("item", "minecraft:axes", id);
                    tag("item", "minecraft:shovels", id);
                    tag("item", "minecraft:hoes", id);
                }
                case "shears" -> tag("item", "minecraft:enchantable/durability", id);
                default -> {
                }
            }
        }
        if (spec.armor != null) {
            final String slot = spec.armor.slot == null ? "chest" : spec.armor.slot.toLowerCase(Locale.ROOT);
            switch (slot) {
                case "head", "helmet" -> tag("item", "minecraft:head_armor", id);
                case "legs", "leggings" -> tag("item", "minecraft:leg_armor", id);
                case "feet", "boots" -> tag("item", "minecraft:foot_armor", id);
                case "body" -> tag("item", "minecraft:enchantable/durability", id);
                default -> tag("item", "minecraft:chest_armor", id);
            }
        }
    }

    private void hotFiles(final PackOutput hotData) {
        for (final Map.Entry<String, byte[]> entry : hotData.files().entrySet()) {
            final String path = entry.getKey();
            if (!path.endsWith(".json")) {
                out.bytes(path, entry.getValue());
                continue;
            }
            final JsonElement json;
            try {
                json = JsonParser.parseString(new String(entry.getValue(), StandardCharsets.UTF_8));
            } catch (final RuntimeException e) {
                AfterburnerLoader.LOGGER.warn("Skipping malformed hot mod data file {}: {}", path, e.getMessage());
                continue;
            }
            if (PackOutput.isTag(path) && json.isJsonObject()) {
                hotTag(path, json.getAsJsonObject());
            } else {
                out.json(path, rewriter.rewrite(json));
            }
        }
    }

    private JsonElement safeEnchantment(final String owner, final String path, final JsonElement json) {
        if (!json.isJsonObject()) {
            return json;
        }
        final JsonObject object = json.getAsJsonObject();
        safeHolderSet(owner, path, object, "supported_items", "item");
        safeHolderSet(owner, path, object, "primary_items", "item");
        safeHolderSet(owner, path, object, "exclusive_set", "enchantment");
        return object;
    }

    private void safeHolderSet(final String owner, final String path, final JsonObject object, final String field,
                               final String registry) {
        final JsonElement value = object.get(field);
        if (value == null) {
            return;
        }
        if (value.isJsonPrimitive() && value.getAsString().startsWith("#")) {
            final Identifier tag = Identifier.tryParse(value.getAsString().substring(1));
            if (tag != null) {
                final JsonObject stub = new JsonObject();
                stub.addProperty("replace", false);
                stub.add("values", new JsonArray());
                out.mergeJson("data/" + tag.getNamespace() + "/tags/" + registry + "/" + tag.getPath() + ".json", stub);
            }
            return;
        }
        final JsonArray ids = value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
        if (value.isJsonPrimitive()) {
            ids.add(value);
        }
        final JsonArray values = new JsonArray();
        for (final JsonElement id : ids) {
            if (id.isJsonPrimitive()) {
                final JsonObject entry = new JsonObject();
                entry.addProperty("id", id.getAsString());
                entry.addProperty("required", false);
                values.add(entry);
            }
        }
        final String tagPath = "enchantment_sets/" + owner + "/" + path + "/" + field;
        final JsonObject tag = new JsonObject();
        tag.add("values", values);
        out.json("data/" + AfterburnerLoader.MODID + "/tags/" + registry + "/" + tagPath + ".json", tag);
        object.addProperty(field, "#" + AfterburnerLoader.MODID + ":" + tagPath);
    }

    private void hotTag(final String path, final JsonObject json) {
        final JsonObject copy = new JsonObject();
        if (json.has("replace")) {
            copy.add("replace", json.get("replace"));
        }
        final JsonArray values = new JsonArray();
        final JsonElement raw = json.get("values");
        if (raw != null && raw.isJsonArray()) {
            for (final JsonElement value : raw.getAsJsonArray()) {
                if (value.isJsonPrimitive()) {
                    final String id = value.getAsString();
                    final JsonObject entry = new JsonObject();
                    entry.addProperty("id", id.startsWith("#") ? id : ContentManager.get().rewrite(id));
                    entry.addProperty("required", false);
                    values.add(entry);
                } else {
                    values.add(rewriter.rewrite(value));
                }
            }
        }
        copy.add("values", values);
        tags.computeIfAbsent(path, p -> new LinkedHashSet<>());
        out.mergeJson(path, copy);
    }

    private void contributed(final Contributions contribution) {
        final String owner = contribution.owner();
        contribution.recipes().forEach((path, json) ->
                out.json("data/" + owner + "/recipe/" + path + ".json", rewriter.rewrite(json)));
        for (final String removal : contribution.recipeRemovals()) {
            final Identifier id = Identifier.tryParse(removal);
            if (id == null) {
                continue;
            }
            if (!ContentRegistration.hasPools()) {
                AfterburnerLoader.LOGGER.warn("{} removes recipe {}, which applies after a restart: this game started "
                        + "without hot mods", owner, id);
                continue;
            }
            out.json("data/" + id.getNamespace() + "/recipe/" + id.getPath() + ".json",
                    type(AfterburnerLoader.MODID + ":removed"));
        }
        contribution.advancements().forEach((path, json) ->
                out.json("data/" + owner + "/advancement/" + path + ".json", rewriter.rewrite(json)));
        contribution.enchantments().forEach((path, json) ->
                out.json("data/" + owner + "/enchantment/" + path + ".json",
                        safeEnchantment(owner, path, rewriter.rewrite(json))));
        contribution.tags().forEach((registry, byTag) -> byTag.forEach((tagId, values) -> {
            for (final String value : values) {
                optionalTag(registry, tagId, value);
            }
        }));
        contribution.dataJson().forEach((path, json) -> {
            final String file = "data/" + path;
            if (PackOutput.isTag(file) && json.isJsonObject()) {
                hotTag(file, json.getAsJsonObject());
            } else {
                out.json(file, rewriter.rewrite(json));
            }
        });
        contribution.dataText().forEach((path, text) -> out.text("data/" + path, text));
    }
}

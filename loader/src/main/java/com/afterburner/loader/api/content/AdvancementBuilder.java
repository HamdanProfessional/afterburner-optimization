package com.afterburner.loader.api.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Objects;
import java.util.function.Function;

public final class AdvancementBuilder {
    private final String name;
    private final Function<AdvancementBuilder, HotAdvancement> registrar;
    private final JsonObject criteria = new JsonObject();
    private final JsonObject rewards = new JsonObject();

    private String parent;
    private String title;
    private String description = "";
    private String icon = "minecraft:book";
    private String frame = "task";
    private String background;
    private boolean showToast = true;
    private boolean announce = true;
    private boolean hidden;
    private boolean requireAll;

    public AdvancementBuilder(final String name, final Function<AdvancementBuilder, HotAdvancement> registrar) {
        this.name = name;
        this.registrar = Objects.requireNonNull(registrar, "registrar");
    }

    public String id() {
        return name;
    }

    public AdvancementBuilder parent(final String parentId) {
        this.parent = parentId;
        return this;
    }

    public AdvancementBuilder title(final String title) {
        this.title = title;
        return this;
    }

    public AdvancementBuilder description(final String description) {
        this.description = description;
        return this;
    }

    public AdvancementBuilder icon(final String itemId) {
        this.icon = itemId;
        return this;
    }

    public AdvancementBuilder frame(final String frame) {
        this.frame = frame;
        return this;
    }

    public AdvancementBuilder background(final String texture) {
        this.background = texture;
        return this;
    }

    public AdvancementBuilder noToast() {
        this.showToast = false;
        return this;
    }

    public AdvancementBuilder noAnnouncement() {
        this.announce = false;
        return this;
    }

    public AdvancementBuilder hidden() {
        this.hidden = true;
        return this;
    }

    public AdvancementBuilder requireAll() {
        this.requireAll = true;
        return this;
    }

    public AdvancementBuilder manual() {
        return criterion("manual", "minecraft:impossible", null);
    }

    public AdvancementBuilder whenObtained(final String itemId) {
        final JsonObject conditions = new JsonObject();
        final JsonArray items = new JsonArray();
        final JsonObject predicate = new JsonObject();
        predicate.addProperty("items", itemId);
        items.add(predicate);
        conditions.add("items", items);
        return criterion("has_" + sanitize(itemId), "minecraft:inventory_changed", conditions);
    }

    public AdvancementBuilder whenPlaced(final String blockId) {
        final JsonObject conditions = new JsonObject();
        final JsonObject location = new JsonObject();
        location.addProperty("type", "minecraft:match_block");
        location.addProperty("blocks", blockId);
        conditions.add("location", location);
        return criterion("placed_" + sanitize(blockId), "minecraft:placed_block", conditions);
    }

    public AdvancementBuilder whenConsumed(final String itemId) {
        final JsonObject conditions = new JsonObject();
        final JsonObject item = new JsonObject();
        item.addProperty("items", itemId);
        conditions.add("item", item);
        return criterion("ate_" + sanitize(itemId), "minecraft:consume_item", conditions);
    }

    public AdvancementBuilder whenKilled(final String entityTypeId) {
        final JsonObject conditions = new JsonObject();
        final JsonObject entity = new JsonObject();
        entity.addProperty("type", "minecraft:entity_properties");
        entity.addProperty("entity", "this");
        final JsonObject predicate = new JsonObject();
        predicate.addProperty("minecraft:entity_type", entityTypeId);
        entity.add("predicate", predicate);
        conditions.add("entity", entity);
        return criterion("killed_" + sanitize(entityTypeId), "minecraft:player_killed_entity", conditions);
    }

    public AdvancementBuilder whenEffectGained(final String effectId) {
        final JsonObject conditions = new JsonObject();
        final JsonObject effects = new JsonObject();
        effects.add(effectId, new JsonObject());
        conditions.add("effects", effects);
        return criterion("effect_" + sanitize(effectId), "minecraft:effects_changed", conditions);
    }

    public AdvancementBuilder whenDimensionEntered(final String dimensionId) {
        final JsonObject conditions = new JsonObject();
        conditions.addProperty("to", dimensionId);
        return criterion("entered_" + sanitize(dimensionId), "minecraft:changed_dimension", conditions);
    }

    public AdvancementBuilder criterion(final String criterionName, final String trigger, final JsonObject conditions) {
        final JsonObject criterion = new JsonObject();
        criterion.addProperty("trigger", trigger);
        if (conditions != null && !conditions.isEmpty()) {
            criterion.add("conditions", conditions);
        }
        criteria.add(criterionName, criterion);
        return this;
    }

    public AdvancementBuilder rewardExperience(final int amount) {
        rewards.addProperty("experience", amount);
        return this;
    }

    public AdvancementBuilder rewardLoot(final String lootTableId) {
        array(rewards, "loot").add(lootTableId);
        return this;
    }

    public AdvancementBuilder rewardRecipe(final String recipeId) {
        array(rewards, "recipes").add(recipeId);
        return this;
    }

    public AdvancementBuilder rewardFunction(final String functionId) {
        rewards.addProperty("function", functionId);
        return this;
    }

    public HotAdvancement register() {
        if (criteria.isEmpty()) {
            manual();
        }
        return registrar.apply(this);
    }

    public String displayTitle() {
        return title == null ? name : title;
    }

    public String displayDescription() {
        return description;
    }

    public JsonObject toJson(final String namespace) {
        final JsonObject json = new JsonObject();
        if (parent != null) {
            json.addProperty("parent", parent.contains(":") ? parent : namespace + ":" + parent);
        }
        final JsonObject display = new JsonObject();
        final JsonObject iconJson = new JsonObject();
        iconJson.addProperty("id", icon);
        display.add("icon", iconJson);
        display.add("title", text("advancements." + namespace + "." + name + ".title", displayTitle()));
        display.add("description", text("advancements." + namespace + "." + name + ".description", description));
        display.addProperty("frame", frame);
        if (background != null) {
            display.addProperty("background", background);
        }
        display.addProperty("show_toast", showToast);
        display.addProperty("announce_to_chat", announce);
        display.addProperty("hidden", hidden);
        json.add("display", display);
        json.add("criteria", criteria.deepCopy());
        final JsonArray requirements = new JsonArray();
        if (requireAll) {
            for (final String key : criteria.keySet()) {
                final JsonArray single = new JsonArray();
                single.add(key);
                requirements.add(single);
            }
        } else {
            final JsonArray any = new JsonArray();
            criteria.keySet().forEach(any::add);
            requirements.add(any);
        }
        json.add("requirements", requirements);
        if (!rewards.isEmpty()) {
            json.add("rewards", rewards.deepCopy());
        }
        return json;
    }

    private static JsonElement text(final String key, final String fallback) {
        final JsonObject text = new JsonObject();
        text.addProperty("translate", key);
        text.addProperty("fallback", fallback);
        return text;
    }

    private static JsonArray array(final JsonObject owner, final String key) {
        if (!owner.has(key)) {
            owner.add(key, new JsonArray());
        }
        return owner.getAsJsonArray(key);
    }

    private static String sanitize(final String id) {
        return id.replace(':', '_').replace('/', '_').replace('#', '_');
    }
}

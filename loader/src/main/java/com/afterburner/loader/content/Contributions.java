package com.afterburner.loader.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Contributions {
    private final String owner;
    private final Runnable onChange;

    private final Map<String, JsonObject> recipes = new ConcurrentHashMap<>();
    private final Set<String> recipeRemovals = ConcurrentHashMap.newKeySet();
    private final Map<String, Map<String, Set<String>>> tags = new ConcurrentHashMap<>();
    private final Map<String, JsonObject> advancements = new ConcurrentHashMap<>();
    private final Map<String, JsonObject> enchantments = new ConcurrentHashMap<>();
    private final Map<String, JsonElement> dataJson = new ConcurrentHashMap<>();
    private final Map<String, String> dataText = new ConcurrentHashMap<>();
    private final Map<String, JsonElement> assetJson = new ConcurrentHashMap<>();

    Contributions(final String owner, final Runnable onChange) {
        this.owner = owner;
        this.onChange = onChange;
    }

    public String owner() {
        return owner;
    }

    public void recipe(final String path, final JsonObject json) {
        recipes.put(path, json);
        onChange.run();
    }

    public void removeRecipe(final String recipeId) {
        if (recipeRemovals.add(recipeId)) {
            onChange.run();
        }
    }

    public void tag(final String registry, final String tagId, final Iterable<String> values) {
        final Set<String> set = tags.computeIfAbsent(registry, r -> new ConcurrentHashMap<>())
                .computeIfAbsent(tagId, t -> java.util.Collections.synchronizedSet(new LinkedHashSet<>()));
        for (final String value : values) {
            set.add(value);
        }
        onChange.run();
    }

    public void advancement(final String path, final JsonObject json) {
        advancements.put(path, json);
        onChange.run();
    }

    public void enchantment(final String path, final JsonObject json) {
        enchantments.put(path, json);
        onChange.run();
    }

    public void dataJson(final String path, final JsonElement json) {
        dataJson.put(path, json);
        onChange.run();
    }

    public void dataText(final String path, final String text) {
        dataText.put(path, text);
        onChange.run();
    }

    public void assetJson(final String path, final JsonElement json) {
        assetJson.put(path, json);
        onChange.run();
    }

    public Map<String, JsonObject> recipes() {
        return Map.copyOf(recipes);
    }

    public Set<String> recipeRemovals() {
        return Set.copyOf(recipeRemovals);
    }

    public Map<String, Map<String, Set<String>>> tags() {
        final Map<String, Map<String, Set<String>>> copy = new java.util.HashMap<>();
        tags.forEach((registry, byTag) -> {
            final Map<String, Set<String>> inner = new java.util.HashMap<>();
            byTag.forEach((tag, values) -> {
                synchronized (values) {
                    inner.put(tag, new LinkedHashSet<>(values));
                }
            });
            copy.put(registry, inner);
        });
        return copy;
    }

    public Map<String, JsonObject> advancements() {
        return Map.copyOf(advancements);
    }

    public Map<String, JsonObject> enchantments() {
        return Map.copyOf(enchantments);
    }

    public Map<String, JsonElement> dataJson() {
        return Map.copyOf(dataJson);
    }

    public Map<String, String> dataText() {
        return Map.copyOf(dataText);
    }

    public Map<String, JsonElement> assetJson() {
        return Map.copyOf(assetJson);
    }

    boolean isEmpty() {
        return recipes.isEmpty() && recipeRemovals.isEmpty() && tags.isEmpty() && advancements.isEmpty()
                && enchantments.isEmpty() && dataJson.isEmpty() && dataText.isEmpty() && assetJson.isEmpty();
    }
}

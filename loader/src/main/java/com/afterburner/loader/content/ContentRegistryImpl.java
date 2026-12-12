package com.afterburner.loader.content;

import com.afterburner.loader.api.content.AdvancementBuilder;
import com.afterburner.loader.api.content.BlockBuilder;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.ContentRegistry;
import com.afterburner.loader.api.content.EffectBuilder;
import com.afterburner.loader.api.content.EnchantmentBuilder;
import com.afterburner.loader.api.content.FluidBuilder;
import com.afterburner.loader.api.content.HotAdvancement;
import com.afterburner.loader.api.content.HotBlock;
import com.afterburner.loader.api.content.HotEffect;
import com.afterburner.loader.api.content.HotEnchantment;
import com.afterburner.loader.api.content.HotFluid;
import com.afterburner.loader.api.content.HotItem;
import com.afterburner.loader.api.content.ItemBehaviors;
import com.afterburner.loader.api.content.ItemBuilder;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.api.content.LootModifiers;
import com.afterburner.loader.api.content.Recipes;
import com.afterburner.loader.content.loot.LootRules;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ContentRegistryImpl implements ContentRegistry, Recipes, LootModifiers {
    private final String owner;
    private final ContentManager manager;
    private final Contributions data;
    private final Map<Identifier, HotEnchantment> enchantments = new LinkedHashMap<>();
    private final Map<Identifier, HotAdvancement> advancements = new LinkedHashMap<>();
    private volatile boolean disposed;

    public ContentRegistryImpl(final String owner) {
        this.owner = owner;
        this.manager = ContentManager.get();
        this.data = manager.contributions(owner);
    }

    public void dispose() {
        disposed = true;
        manager.removeOwner(owner);
        EnchantmentHooks.removeOwner(owner);
    }

    private void checkOpen() {
        if (disposed) {
            throw new IllegalStateException("Hot mod " + owner + " has been unloaded");
        }
    }

    private Identifier own(final String name) {
        Objects.requireNonNull(name, "name");
        final String path = name.contains(":") ? name.substring(name.indexOf(':') + 1) : name;
        if (name.contains(":") && !name.startsWith(owner + ":")) {
            throw new IllegalArgumentException("Hot content ids must be in the hot mod's namespace '" + owner
                    + "', got '" + name + "'");
        }
        if (!Identifier.isValidPath(path) || path.isEmpty()) {
            throw new IllegalArgumentException("Invalid content name '" + name
                    + "' (use lowercase letters, digits, _, -, . and /)");
        }
        return Identifier.fromNamespaceAndPath(owner, path);
    }

    private Identifier parse(final String id) {
        if (id.contains(":")) {
            return Identifier.parse(id);
        }
        final Identifier own = Identifier.fromNamespaceAndPath(owner, id);
        if (manager.definition(own) != null || manager.blockSlot(own) != null || manager.itemSlot(own) != null
                || manager.fluidSlot(own) != null || manager.effectSlot(own) != null) {
            return own;
        }
        return Identifier.withDefaultNamespace(id);
    }

    @Override
    public BlockBuilder block(final String name) {
        return block(name, BlockKind.CUBE);
    }

    @Override
    public BlockBuilder block(final String name, final BlockKind kind) {
        checkOpen();
        return new BlockBuilder(own(name).getPath(), kind, this::registerBlock);
    }

    private HotBlock registerBlock(final BlockBuilder builder) {
        checkOpen();
        final Identifier id = own(builder.id());
        manager.defineBlock(owner, id, builder.spec(), builder.behaviors(), builder.itemBehaviors());
        return new HotHandles.BlockHandle(id, builder.kind());
    }

    @Override
    public ItemBuilder item(final String name) {
        checkOpen();
        return new ItemBuilder(own(name).getPath(), new ItemSpec(), new ItemBehaviors(), this::registerItem);
    }

    private HotItem registerItem(final ItemBuilder builder) {
        checkOpen();
        final Identifier id = own(builder.id());
        manager.defineItem(owner, id, builder.spec(), builder.behaviors());
        return new HotHandles.ItemHandle(id);
    }

    @Override
    public FluidBuilder fluid(final String name) {
        checkOpen();
        return new FluidBuilder(own(name).getPath(), this::registerFluid);
    }

    private HotFluid registerFluid(final FluidBuilder builder) {
        checkOpen();
        final Identifier id = own(builder.id());
        manager.defineFluid(owner, id, builder.spec(), builder.behaviors());
        return new HotHandles.FluidHandle(id);
    }

    @Override
    public EffectBuilder effect(final String name) {
        checkOpen();
        return new EffectBuilder(own(name).getPath(), this::registerEffect);
    }

    private HotEffect registerEffect(final EffectBuilder builder) {
        checkOpen();
        final Identifier id = own(builder.id());
        manager.defineEffect(owner, id, builder.spec(), builder.behaviors());
        return new HotHandles.EffectHandle(id);
    }

    @Override
    public EnchantmentBuilder enchantment(final String name) {
        checkOpen();
        return new EnchantmentBuilder(own(name).getPath(), this::registerEnchantment);
    }

    private HotEnchantment registerEnchantment(final EnchantmentBuilder builder) {
        checkOpen();
        final Identifier id = own(builder.id());
        data.enchantment(id.getPath(), builder.toJson(owner));
        if (builder.isCurse()) {
            data.tag("enchantment", "minecraft:curse", List.of(id.toString()));
        }
        if (builder.isTreasure()) {
            data.tag("enchantment", "minecraft:treasure", List.of(id.toString()));
        } else {
            data.tag("enchantment", "minecraft:non_treasure", List.of(id.toString()));
            if (builder.isDiscoverable()) {
                data.tag("enchantment", "minecraft:in_enchanting_table", List.of(id.toString()));
            }
        }
        if (builder.isTradeable()) {
            data.tag("enchantment", "minecraft:tradeable", List.of(id.toString()));
        }
        if (builder.isDiscoverable()) {
            data.tag("enchantment", "minecraft:on_random_loot", List.of(id.toString()));
            data.tag("enchantment", "minecraft:on_mob_spawn_equipment", List.of(id.toString()));
        }
        EnchantmentHooks.register(owner, id, builder);
        final HotEnchantment handle = new HotHandles.EnchantmentHandle(id);
        enchantments.put(id, handle);
        return handle;
    }

    @Override
    public AdvancementBuilder advancement(final String name) {
        checkOpen();
        return new AdvancementBuilder(own(name).getPath(), this::registerAdvancement);
    }

    private HotAdvancement registerAdvancement(final AdvancementBuilder builder) {
        checkOpen();
        final Identifier id = own(builder.id());
        data.advancement(id.getPath(), builder.toJson(owner));
        final HotAdvancement handle = new HotHandles.AdvancementHandle(id);
        advancements.put(id, handle);
        return handle;
    }

    @Override
    public Recipes recipes() {
        return this;
    }

    private JsonObject result(final String item, final int count) {
        final JsonObject result = new JsonObject();
        result.addProperty("id", ref(item));
        if (count != 1) {
            result.addProperty("count", Math.max(1, count));
        }
        return result;
    }

    private String ref(final String value) {
        final String trimmed = value.trim();
        if (!trimmed.startsWith("#")) {
            return parse(trimmed).toString();
        }
        final String tag = trimmed.substring(1);
        if (tag.contains(":")) {
            return trimmed;
        }
        final boolean own = data.tags().getOrDefault("item", java.util.Map.of()).containsKey(owner + ":" + tag);
        return "#" + (own ? owner : "minecraft") + ":" + tag;
    }

    @Override
    public ShapedRecipeBuilder shaped(final String name, final String result, final int count) {
        checkOpen();
        final Identifier id = own(name);
        return new ShapedRecipeBuilder() {
            private final List<String> rows = new ArrayList<>();
            private final JsonObject key = new JsonObject();
            private String category = "misc";
            private String group;

            @Override
            public ShapedRecipeBuilder pattern(final String... pattern) {
                rows.clear();
                rows.addAll(List.of(pattern));
                return this;
            }

            @Override
            public ShapedRecipeBuilder key(final char symbol, final String itemOrTag) {
                key.addProperty(String.valueOf(symbol), ref(itemOrTag));
                return this;
            }

            @Override
            public ShapedRecipeBuilder category(final String value) {
                category = value;
                return this;
            }

            @Override
            public ShapedRecipeBuilder group(final String value) {
                group = value;
                return this;
            }

            @Override
            public void register() {
                if (rows.isEmpty()) {
                    throw new IllegalStateException("Shaped recipe " + id + " has no pattern");
                }
                final JsonObject json = new JsonObject();
                json.addProperty("type", "minecraft:crafting_shaped");
                json.addProperty("category", category);
                if (group != null) {
                    json.addProperty("group", group);
                }
                json.add("key", key.deepCopy());
                final JsonArray pattern = new JsonArray();
                rows.forEach(pattern::add);
                json.add("pattern", pattern);
                json.add("result", result(result, count));
                data.recipe(id.getPath(), json);
            }
        };
    }

    @Override
    public void shapeless(final String name, final String result, final int count, final String... ingredients) {
        checkOpen();
        final JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        json.addProperty("category", "misc");
        final JsonArray list = new JsonArray();
        for (final String ingredient : ingredients) {
            list.add(ref(ingredient));
        }
        json.add("ingredients", list);
        json.add("result", result(result, count));
        data.recipe(own(name).getPath(), json);
    }

    private void cooking(final String type, final String name, final String input, final String result,
                         final float experience, final int cookTicks) {
        checkOpen();
        final JsonObject json = new JsonObject();
        json.addProperty("type", type);
        json.addProperty("ingredient", ref(input));
        json.add("result", result(result, 1));
        json.addProperty("experience", experience);
        json.addProperty("cookingtime", Math.max(1, cookTicks));
        data.recipe(own(name).getPath(), json);
    }

    @Override
    public void smelting(final String name, final String input, final String result, final float experience,
                         final int cookTicks) {
        cooking("minecraft:smelting", name, input, result, experience, cookTicks);
    }

    @Override
    public void blasting(final String name, final String input, final String result, final float experience,
                         final int cookTicks) {
        cooking("minecraft:blasting", name, input, result, experience, cookTicks);
    }

    @Override
    public void smoking(final String name, final String input, final String result, final float experience,
                        final int cookTicks) {
        cooking("minecraft:smoking", name, input, result, experience, cookTicks);
    }

    @Override
    public void campfire(final String name, final String input, final String result, final float experience,
                         final int cookTicks) {
        cooking("minecraft:campfire_cooking", name, input, result, experience, cookTicks);
    }

    @Override
    public void stonecutting(final String name, final String input, final String result, final int count) {
        checkOpen();
        final JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:stonecutting");
        json.addProperty("ingredient", ref(input));
        json.add("result", result(result, count));
        data.recipe(own(name).getPath(), json);
    }

    @Override
    public void smithing(final String name, final String template, final String base, final String addition,
                         final String result) {
        checkOpen();
        final JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:smithing_transform");
        json.addProperty("template", ref(template));
        json.addProperty("base", ref(base));
        json.addProperty("addition", ref(addition));
        json.add("result", result(result, 1));
        data.recipe(own(name).getPath(), json);
    }

    @Override
    public void raw(final String name, final JsonObject json) {
        checkOpen();
        data.recipe(own(name).getPath(), json.deepCopy());
    }

    @Override
    public void remove(final String recipeId) {
        checkOpen();
        data.removeRecipe(parse(recipeId).toString());
    }

    @Override
    public LootModifiers loot() {
        return this;
    }

    @Override
    public void add(final String tablePattern, final String itemId, final int min, final int max, final float chance) {
        checkOpen();
        LootRules.add(owner, tablePattern, LootRules.add(itemId, min, max, chance));
    }

    @Override
    public void remove(final String tablePattern, final String itemId) {
        checkOpen();
        LootRules.add(owner, tablePattern, LootRules.remove(itemId));
    }

    @Override
    public void replace(final String tablePattern, final String fromItem, final String toItem) {
        checkOpen();
        LootRules.add(owner, tablePattern, LootRules.replace(fromItem, toItem));
    }

    @Override
    public void modify(final String tablePattern, final LootRule rule) {
        checkOpen();
        LootRules.add(owner, tablePattern, LootRules.custom(rule));
    }

    @Override
    public void tag(final String registry, final String tagId, final String... values) {
        checkOpen();
        final String tag = tagId.startsWith("#") ? tagId.substring(1) : tagId;
        data.tag(registry, parseTag(tag).toString(), List.of(values));
    }

    private Identifier parseTag(final String tag) {
        return tag.contains(":") ? Identifier.parse(tag) : Identifier.fromNamespaceAndPath(owner, tag);
    }

    @Override
    public void dataFile(final String path, final JsonElement json) {
        checkOpen();
        data.dataJson(cleanPath(path), json.deepCopy());
    }

    @Override
    public void dataText(final String path, final String text) {
        checkOpen();
        data.dataText(cleanPath(path), text);
    }

    @Override
    public void assetFile(final String path, final JsonElement json) {
        checkOpen();
        data.assetJson(cleanPath(path), json.deepCopy());
    }

    private static String cleanPath(final String path) {
        String clean = path.replace('\\', '/');
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        if (clean.startsWith("data/") || clean.startsWith("assets/")) {
            clean = clean.substring(clean.indexOf('/') + 1);
        }
        if (clean.contains("..") || clean.isEmpty()) {
            throw new IllegalArgumentException("Invalid pack path '" + path + "'");
        }
        return clean;
    }

    @Override
    public Optional<HotBlock> findBlock(final String id) {
        final Identifier parsed = parse(id);
        final BlockSlot slot = manager.blockSlot(parsed);
        return slot == null ? Optional.empty()
                : Optional.of(new HotHandles.BlockHandle(parsed, slot.kind()));
    }

    @Override
    public Optional<HotItem> findItem(final String id) {
        final Identifier parsed = parse(id);
        return manager.itemSlot(parsed) == null ? Optional.empty() : Optional.of(new HotHandles.ItemHandle(parsed));
    }

    @Override
    public Optional<HotFluid> findFluid(final String id) {
        final Identifier parsed = parse(id);
        return manager.fluidSlot(parsed) == null ? Optional.empty() : Optional.of(new HotHandles.FluidHandle(parsed));
    }

    @Override
    public Optional<HotEffect> findEffect(final String id) {
        final Identifier parsed = parse(id);
        return manager.effectSlot(parsed) == null ? Optional.empty() : Optional.of(new HotHandles.EffectHandle(parsed));
    }

    @Override
    public Identifier resolve(final String id) {
        final Identifier resolved = manager.resolveId(parse(id).toString());
        return resolved != null ? resolved : parse(id);
    }

    @Override
    public ItemStack stack(final String id, final int count) {
        final Identifier resolved = resolve(id);
        final Optional<Item> item = BuiltInRegistries.ITEM.getOptional(resolved);
        return item.map(value -> new ItemStack(value, Math.max(1, count))).orElse(ItemStack.EMPTY);
    }
}

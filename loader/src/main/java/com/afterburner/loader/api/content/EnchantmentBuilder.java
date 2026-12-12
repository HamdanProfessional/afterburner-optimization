package com.afterburner.loader.api.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public final class EnchantmentBuilder {
    private final String name;
    private final Function<EnchantmentBuilder, HotEnchantment> registrar;

    String displayName;
    int maxLevel = 1;
    int weight = 5;
    int anvilCost = 2;
    int minCostBase = 1;
    int minCostPerLevel = 10;
    int maxCostBase = 51;
    int maxCostPerLevel = 10;
    String supportedItems = "#minecraft:enchantable/durability";
    String primaryItems;
    String exclusiveSet;
    final List<String> slots = new ArrayList<>(List.of("any"));
    JsonObject effects = new JsonObject();
    boolean treasure;
    boolean curse;
    boolean tradeable = true;
    boolean discoverable = true;

    public AttackHook onAttack;
    public BreakHook onBlockBreak;
    public TickHook onTick;
    public HurtHook onHurt;

    public EnchantmentBuilder(final String name, final Function<EnchantmentBuilder, HotEnchantment> registrar) {
        this.name = name;
        this.registrar = Objects.requireNonNull(registrar, "registrar");
    }

    public String id() {
        return name;
    }

    public EnchantmentBuilder name(final String displayName) {
        this.displayName = displayName;
        return this;
    }

    public EnchantmentBuilder maxLevel(final int level) {
        this.maxLevel = Math.max(1, Math.min(255, level));
        return this;
    }

    public EnchantmentBuilder weight(final int weight) {
        this.weight = Math.max(1, Math.min(1024, weight));
        return this;
    }

    public EnchantmentBuilder anvilCost(final int cost) {
        this.anvilCost = Math.max(0, cost);
        return this;
    }

    public EnchantmentBuilder minCost(final int base, final int perLevelAboveFirst) {
        this.minCostBase = base;
        this.minCostPerLevel = perLevelAboveFirst;
        return this;
    }

    public EnchantmentBuilder maxCost(final int base, final int perLevelAboveFirst) {
        this.maxCostBase = base;
        this.maxCostPerLevel = perLevelAboveFirst;
        return this;
    }

    public EnchantmentBuilder supportedItems(final String itemsOrTag) {
        this.supportedItems = itemsOrTag;
        return this;
    }

    public EnchantmentBuilder primaryItems(final String itemsOrTag) {
        this.primaryItems = itemsOrTag;
        return this;
    }

    public EnchantmentBuilder exclusiveWith(final String enchantmentOrTag) {
        this.exclusiveSet = enchantmentOrTag;
        return this;
    }

    public EnchantmentBuilder slots(final String... groups) {
        this.slots.clear();
        this.slots.addAll(List.of(groups));
        return this;
    }

    public EnchantmentBuilder effect(final String component, final JsonElement value) {
        this.effects.add(component, value);
        return this;
    }

    public EnchantmentBuilder attribute(final String attribute, final double perLevel, final String operation) {
        final JsonArray list = effects.has("minecraft:attributes")
                ? effects.getAsJsonArray("minecraft:attributes") : new JsonArray();
        final JsonObject entry = new JsonObject();
        entry.addProperty("attribute", attribute);
        entry.addProperty("id", name + "_" + list.size());
        final JsonObject amount = new JsonObject();
        amount.addProperty("type", "minecraft:linear");
        amount.addProperty("base", perLevel);
        amount.addProperty("per_level_above_first", perLevel);
        entry.add("amount", amount);
        entry.addProperty("operation", operation);
        list.add(entry);
        effects.add("minecraft:attributes", list);
        return this;
    }

    public EnchantmentBuilder treasure() {
        this.treasure = true;
        return this;
    }

    public EnchantmentBuilder curse() {
        this.curse = true;
        this.treasure = true;
        return this;
    }

    public EnchantmentBuilder notTradeable() {
        this.tradeable = false;
        return this;
    }

    public EnchantmentBuilder notDiscoverable() {
        this.discoverable = false;
        return this;
    }

    public EnchantmentBuilder onAttack(final AttackHook hook) {
        this.onAttack = hook;
        return this;
    }

    public EnchantmentBuilder onBlockBreak(final BreakHook hook) {
        this.onBlockBreak = hook;
        return this;
    }

    public EnchantmentBuilder onTick(final TickHook hook) {
        this.onTick = hook;
        return this;
    }

    public EnchantmentBuilder onHurt(final HurtHook hook) {
        this.onHurt = hook;
        return this;
    }

    public HotEnchantment register() {
        return registrar.apply(this);
    }

    public JsonObject toJson(final String namespace) {
        final JsonObject json = new JsonObject();
        final JsonObject description = new JsonObject();
        description.addProperty("translate", "enchantment." + namespace + "." + name);
        if (displayName != null) {
            description.addProperty("fallback", displayName);
        }
        json.add("description", description);
        json.add("supported_items", idList(supportedItems));
        if (primaryItems != null) {
            json.add("primary_items", idList(primaryItems));
        }
        if (exclusiveSet != null) {
            json.add("exclusive_set", idList(exclusiveSet));
        }
        json.addProperty("weight", weight);
        json.addProperty("max_level", maxLevel);
        json.add("min_cost", cost(minCostBase, minCostPerLevel));
        json.add("max_cost", cost(maxCostBase, maxCostPerLevel));
        json.addProperty("anvil_cost", anvilCost);
        final JsonArray slotArray = new JsonArray();
        slots.forEach(slotArray::add);
        json.add("slots", slotArray);
        json.add("effects", effects.deepCopy());
        return json;
    }

    public boolean isTreasure() {
        return treasure;
    }

    public boolean isCurse() {
        return curse;
    }

    public boolean isTradeable() {
        return tradeable;
    }

    public boolean isDiscoverable() {
        return discoverable;
    }

    public String displayName() {
        return displayName;
    }

    private static JsonObject cost(final int base, final int perLevel) {
        final JsonObject cost = new JsonObject();
        cost.addProperty("base", base);
        cost.addProperty("per_level_above_first", perLevel);
        return cost;
    }

    private static JsonElement idList(final String value) {
        if (value.contains(",")) {
            final JsonArray array = new JsonArray();
            for (final String part : value.split(",")) {
                array.add(part.trim());
            }
            return array;
        }
        return new com.google.gson.JsonPrimitive(value.trim());
    }

    @FunctionalInterface
    public interface AttackHook {
        void attack(ServerLevel level, LivingEntity attacker, LivingEntity target, int enchantmentLevel,
                    ItemStack weapon, float damage);
    }

    @FunctionalInterface
    public interface BreakHook {
        void broken(ServerLevel level, Player player, BlockPos pos, BlockState state, int enchantmentLevel,
                    ItemStack tool);
    }

    @FunctionalInterface
    public interface TickHook {
        void tick(ServerLevel level, LivingEntity wearer, int enchantmentLevel, ItemStack stack);
    }

    @FunctionalInterface
    public interface HurtHook {
        float hurt(ServerLevel level, LivingEntity wearer, DamageSource source, float damage, int enchantmentLevel,
                   ItemStack stack);
    }
}

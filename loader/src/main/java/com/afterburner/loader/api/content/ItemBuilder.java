package com.afterburner.loader.api.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Objects;
import java.util.function.Function;

public final class ItemBuilder {
    private final String name;
    private final ItemSpec spec;
    private final ItemBehaviors behaviors;
    private final Function<ItemBuilder, HotItem> registrar;

    public ItemBuilder(final String name, final ItemSpec spec, final ItemBehaviors behaviors,
                       final Function<ItemBuilder, HotItem> registrar) {
        this.name = name;
        this.spec = Objects.requireNonNull(spec, "spec");
        this.behaviors = Objects.requireNonNull(behaviors, "behaviors");
        this.registrar = registrar;
    }

    public String id() {
        return name;
    }

    public ItemSpec spec() {
        return spec;
    }

    public ItemBehaviors behaviors() {
        return behaviors;
    }

    public ItemBuilder name(final String displayName) {
        spec.name = displayName;
        return this;
    }

    public ItemBuilder texture(final String texture) {
        spec.texture = texture;
        return this;
    }

    public ItemBuilder overlayTexture(final String texture) {
        spec.textureOverlay = texture;
        return this;
    }

    public ItemBuilder model(final String model) {
        spec.model = model;
        return this;
    }

    public ItemBuilder handheld() {
        spec.handheld = true;
        return this;
    }

    public ItemBuilder tooltip(final String... lines) {
        for (final String line : lines) {
            spec.tooltip.add(line);
        }
        return this;
    }

    public ItemBuilder glint() {
        spec.glint = true;
        return this;
    }

    public ItemBuilder creativeTab(final String tab) {
        spec.creativeTab = tab;
        return this;
    }

    public ItemBuilder rarity(final String rarity) {
        spec.rarity = rarity;
        return this;
    }

    public ItemBuilder stacksTo(final int max) {
        if (max < 1 || max > 99) {
            throw new IllegalArgumentException("Stack size must be 1-99");
        }
        spec.maxStackSize = max;
        return this;
    }

    public ItemBuilder durability(final int maxDamage) {
        if (maxDamage < 0) {
            throw new IllegalArgumentException("Durability must be >= 0");
        }
        spec.durability = maxDamage;
        if (maxDamage > 0) {
            spec.maxStackSize = 1;
        }
        return this;
    }

    public ItemBuilder fireResistant() {
        spec.fireResistant = true;
        return this;
    }

    public ItemBuilder enchantability(final int value) {
        spec.enchantability = value;
        return this;
    }

    public ItemBuilder repairedWith(final String itemOrTag) {
        spec.repairItem = itemOrTag;
        return this;
    }

    public ItemBuilder craftingRemainder(final String itemId) {
        spec.craftingRemainder = itemId;
        return this;
    }

    public ItemBuilder burnTime(final int ticks) {
        spec.burnTime = ticks;
        return this;
    }

    public ItemBuilder cooldown(final float seconds) {
        spec.cooldownSeconds = seconds;
        return this;
    }

    public ItemBuilder useAnimation(final String animation, final int ticks) {
        spec.useAnimation = animation;
        spec.useDuration = ticks;
        return this;
    }

    public ItemBuilder tag(final String... tags) {
        for (final String tag : tags) {
            spec.tags.add(tag.startsWith("#") ? tag.substring(1) : tag);
        }
        return this;
    }

    public ItemBuilder component(final String componentId, final JsonElement value) {
        if (spec.components == null) {
            spec.components = new JsonObject();
        }
        spec.components.add(componentId, value);
        return this;
    }

    public ItemBuilder food(final int nutrition, final float saturation) {
        final ItemSpec.FoodSpec food = foodSpec();
        food.nutrition = nutrition;
        food.saturation = saturation;
        return this;
    }

    public ItemBuilder alwaysEdible() {
        foodSpec().alwaysEdible = true;
        return this;
    }

    public ItemBuilder eatSeconds(final float seconds) {
        foodSpec().eatSeconds = seconds;
        return this;
    }

    public ItemBuilder drink() {
        foodSpec().drink = true;
        return this;
    }

    public ItemBuilder eatenInto(final String itemId) {
        foodSpec().convertsTo = itemId;
        return this;
    }

    public ItemBuilder foodEffect(final String effectId, final int duration, final int amplifier, final float chance) {
        foodSpec().effects.add(new ItemSpec.EffectChance(effectId, duration, amplifier, chance));
        return this;
    }

    private ItemSpec.FoodSpec foodSpec() {
        if (spec.food == null) {
            spec.food = new ItemSpec.FoodSpec();
        }
        return spec.food;
    }

    public ItemBuilder tool(final String type, final String tier) {
        final ItemSpec.ToolSpec tool = toolSpec();
        tool.type = type;
        tool.tier = tier;
        spec.maxStackSize = 1;
        spec.handheld = true;
        return this;
    }

    public ItemBuilder pickaxe(final String tier) {
        return tool("pickaxe", tier);
    }

    public ItemBuilder axe(final String tier) {
        return tool("axe", tier);
    }

    public ItemBuilder shovel(final String tier) {
        return tool("shovel", tier);
    }

    public ItemBuilder hoe(final String tier) {
        return tool("hoe", tier);
    }

    public ItemBuilder sword(final String tier) {
        return tool("sword", tier);
    }

    public ItemBuilder attack(final float damage, final float speed) {
        final ItemSpec.ToolSpec tool = toolSpec();
        tool.attackDamage = damage;
        tool.attackSpeed = speed;
        return this;
    }

    public ItemBuilder miningSpeed(final float speed) {
        toolSpec().miningSpeed = speed;
        return this;
    }

    public ItemBuilder hitEffect(final String effectId, final int duration, final int amplifier, final float chance) {
        toolSpec().onHitEffects.add(new ItemSpec.EffectChance(effectId, duration, amplifier, chance));
        return this;
    }

    private ItemSpec.ToolSpec toolSpec() {
        if (spec.tool == null) {
            spec.tool = new ItemSpec.ToolSpec();
        }
        return spec.tool;
    }

    public ItemBuilder armor(final String slot, final int defense, final String equipmentAsset) {
        final ItemSpec.ArmorSpec armor = armorSpec();
        armor.slot = slot;
        armor.defense = defense;
        armor.equipmentAsset = equipmentAsset;
        spec.maxStackSize = 1;
        return this;
    }

    public ItemBuilder toughness(final float toughness) {
        armorSpec().toughness = toughness;
        return this;
    }

    public ItemBuilder knockbackResistance(final float value) {
        armorSpec().knockbackResistance = value;
        return this;
    }

    public ItemBuilder wornEffect(final String effectId, final int amplifier) {
        armorSpec().wornEffects.add(new ItemSpec.EffectChance(effectId, 220, amplifier, 1.0F));
        return this;
    }

    private ItemSpec.ArmorSpec armorSpec() {
        if (spec.armor == null) {
            spec.armor = new ItemSpec.ArmorSpec();
        }
        return spec.armor;
    }

    public ItemBuilder onUse(final ItemBehaviors.Use callback) {
        behaviors.onUse = callback;
        return this;
    }

    public ItemBuilder onUseOn(final ItemBehaviors.UseOn callback) {
        behaviors.onUseOn = callback;
        return this;
    }

    public ItemBuilder onHitEntity(final ItemBehaviors.HitEntity callback) {
        behaviors.onHitEntity = callback;
        return this;
    }

    public ItemBuilder onInteractEntity(final ItemBehaviors.InteractEntity callback) {
        behaviors.onInteractEntity = callback;
        return this;
    }

    public ItemBuilder onMineBlock(final ItemBehaviors.MineBlock callback) {
        behaviors.onMineBlock = callback;
        return this;
    }

    public ItemBuilder onInventoryTick(final ItemBehaviors.InventoryTick callback) {
        behaviors.onInventoryTick = callback;
        return this;
    }

    public ItemBuilder onFinishUsing(final ItemBehaviors.FinishUsing callback) {
        behaviors.onFinishUsing = callback;
        return this;
    }

    public ItemBuilder onReleaseUsing(final ItemBehaviors.ReleaseUsing callback) {
        behaviors.onReleaseUsing = callback;
        return this;
    }

    public ItemBuilder onCrafted(final ItemBehaviors.Crafted callback) {
        behaviors.onCrafted = callback;
        return this;
    }

    public ItemBuilder dynamicTooltip(final ItemBehaviors.Tooltip callback) {
        behaviors.tooltip = callback;
        return this;
    }

    public ItemBuilder foil(final ItemBehaviors.Foil callback) {
        behaviors.foil = callback;
        return this;
    }

    public HotItem register() {
        if (registrar == null) {
            throw new IllegalStateException("This item builder belongs to a block; register the block instead");
        }
        return registrar.apply(this);
    }
}

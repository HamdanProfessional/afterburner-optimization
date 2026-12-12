package com.afterburner.loader.api.content;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

public final class BlockBuilder {
    private final String name;
    private final BlockSpec spec;
    private final BlockBehaviors behaviors;
    private final ItemBehaviors itemBehaviors;
    private final Function<BlockBuilder, HotBlock> registrar;

    public BlockBuilder(final String name, final BlockKind kind, final Function<BlockBuilder, HotBlock> registrar) {
        this.name = name;
        this.spec = new BlockSpec();
        this.spec.kind = kind.id();
        this.behaviors = new BlockBehaviors();
        this.itemBehaviors = new ItemBehaviors();
        this.registrar = Objects.requireNonNull(registrar, "registrar");
        if (kind == BlockKind.PLANT) {
            spec.collision = false;
            spec.occludes = false;
            spec.renderType = "cutout";
            spec.hardness = 0.0F;
            spec.resistance = 0.0F;
            spec.sound = "grass";
            spec.mapColor = "plant";
            spec.tool = "none";
            spec.pushReaction = "destroy";
            spec.replaceable = false;
        } else if (kind == BlockKind.PILLAR) {
            spec.sound = "wood";
            spec.mapColor = "wood";
            spec.tool = "axe";
            spec.hardness = 2.0F;
            spec.resistance = 2.0F;
        }
    }

    public String id() {
        return name;
    }

    public BlockKind kind() {
        return BlockKind.byId(spec.kind);
    }

    public BlockSpec spec() {
        return spec;
    }

    public BlockBehaviors behaviors() {
        return behaviors;
    }

    public ItemBehaviors itemBehaviors() {
        return itemBehaviors;
    }

    public BlockBuilder name(final String displayName) {
        spec.name = displayName;
        return this;
    }

    public BlockBuilder texture(final String texture) {
        spec.textures.put("all", texture);
        return this;
    }

    public BlockBuilder texture(final String face, final String texture) {
        spec.textures.put(face, texture);
        return this;
    }

    public BlockBuilder activeTexture(final String face, final String texture) {
        spec.activeTextures.put(face, texture);
        return this;
    }

    public BlockBuilder model(final String model) {
        spec.model = model;
        return this;
    }

    public BlockBuilder activeModel(final String model) {
        spec.activeModel = model;
        return this;
    }

    public BlockBuilder transparent() {
        spec.occludes = false;
        spec.renderType = "cutout";
        spec.redstoneConductor = false;
        return this;
    }

    public BlockBuilder translucent() {
        spec.occludes = false;
        spec.renderType = "translucent";
        spec.redstoneConductor = false;
        return this;
    }

    public BlockBuilder emissive() {
        spec.emissive = true;
        return this;
    }

    public BlockBuilder strength(final float hardness, final float resistance) {
        spec.hardness = hardness;
        spec.resistance = resistance;
        return this;
    }

    public BlockBuilder unbreakable() {
        spec.hardness = -1.0F;
        spec.resistance = 3_600_000.0F;
        return this;
    }

    public BlockBuilder instabreak() {
        spec.hardness = 0.0F;
        spec.resistance = 0.0F;
        return this;
    }

    public BlockBuilder light(final int level) {
        spec.light = clampLight(level);
        return this;
    }

    public BlockBuilder activeLight(final int level) {
        spec.activeLight = clampLight(level);
        return this;
    }

    public BlockBuilder friction(final float friction) {
        spec.friction = friction;
        return this;
    }

    public BlockBuilder speedFactor(final float factor) {
        spec.speedFactor = factor;
        return this;
    }

    public BlockBuilder jumpFactor(final float factor) {
        spec.jumpFactor = factor;
        return this;
    }

    public BlockBuilder bounce(final float restitution) {
        spec.bounce = Math.max(0.0F, restitution);
        return this;
    }

    public BlockBuilder fallDamageReduction(final float fraction) {
        spec.fallDamageReduction = Math.max(0.0F, Math.min(1.0F, fraction));
        return this;
    }

    public BlockBuilder sound(final String soundType) {
        spec.sound = soundType;
        return this;
    }

    public BlockBuilder mapColor(final String color) {
        spec.mapColor = color;
        return this;
    }

    public BlockBuilder noCollision() {
        spec.collision = false;
        spec.occludes = false;
        return this;
    }

    public BlockBuilder randomTicks() {
        spec.randomTicks = true;
        return this;
    }

    public BlockBuilder flammable(final int catchOdds, final int burnOdds) {
        spec.fireSpread = catchOdds;
        spec.flammability = burnOdds;
        return this;
    }

    public BlockBuilder replaceable() {
        spec.replaceable = true;
        return this;
    }

    public BlockBuilder pushReaction(final String reaction) {
        spec.pushReaction = reaction;
        return this;
    }

    public BlockBuilder redstonePower(final int power) {
        spec.redstonePower = Math.max(0, Math.min(15, power));
        return this;
    }

    public BlockBuilder notRedstoneConductor() {
        spec.redstoneConductor = false;
        return this;
    }

    public BlockBuilder plantOnAnySurface() {
        spec.plantOnAnySurface = true;
        return this;
    }

    public BlockBuilder tool(final String tool) {
        spec.tool = tool;
        return this;
    }

    public BlockBuilder requiresTool(final String tool, final String tier) {
        spec.tool = tool;
        spec.toolTier = tier;
        spec.requiresTool = true;
        return this;
    }

    public BlockBuilder dropsSelf() {
        spec.drops = "self";
        return this;
    }

    public BlockBuilder dropsNothing() {
        spec.drops = "none";
        return this;
    }

    public BlockBuilder dropsItem(final String itemId, final int min, final int max) {
        spec.drops = "item";
        spec.dropItem = itemId;
        spec.dropMin = Math.max(0, min);
        spec.dropMax = Math.max(spec.dropMin, max);
        return this;
    }

    public BlockBuilder fortune() {
        spec.fortune = true;
        return this;
    }

    public BlockBuilder silkTouch() {
        spec.silkTouch = true;
        return this;
    }

    public BlockBuilder lootTable(final String tableId) {
        spec.drops = "table";
        spec.lootTable = tableId;
        return this;
    }

    public BlockBuilder experience(final int min, final int max) {
        spec.xpMin = Math.max(0, min);
        spec.xpMax = Math.max(spec.xpMin, max);
        return this;
    }

    public BlockBuilder tag(final String... tags) {
        for (final String tag : tags) {
            spec.tags.add(tag.startsWith("#") ? tag.substring(1) : tag);
        }
        return this;
    }

    public BlockBuilder noItem() {
        spec.hasItem = false;
        return this;
    }

    public BlockBuilder item(final Consumer<ItemBuilder> editor) {
        editor.accept(new ItemBuilder(name, spec.item, itemBehaviors, null));
        return this;
    }

    public BlockBuilder inventory(final int slots) {
        spec.inventorySize = Math.max(0, Math.min(54, slots));
        return this;
    }

    public BlockBuilder outputSlots(final int... slots) {
        spec.outputSlots.clear();
        for (final int slot : slots) {
            if (slot >= 0 && slot < 54 && !spec.outputSlots.contains(slot)) {
                spec.outputSlots.add(slot);
            }
        }
        return this;
    }

    public BlockBuilder onMachineTick(final int interval, final BlockBehaviors.MachineTick callback) {
        spec.tickInterval = Math.max(1, interval);
        behaviors.onMachineTick = callback;
        return this;
    }

    public BlockBuilder onUse(final BlockBehaviors.UseWithoutItem callback) {
        behaviors.onUse = callback;
        return this;
    }

    public BlockBuilder onUseWithItem(final BlockBehaviors.UseWithItem callback) {
        behaviors.onUseWithItem = callback;
        return this;
    }

    public BlockBuilder onAttack(final BlockBehaviors.Attack callback) {
        behaviors.onAttack = callback;
        return this;
    }

    public BlockBuilder onPlaced(final BlockBehaviors.Placed callback) {
        behaviors.onPlaced = callback;
        return this;
    }

    public BlockBuilder onBroken(final BlockBehaviors.Broken callback) {
        behaviors.onBroken = callback;
        return this;
    }

    public BlockBuilder onStepOn(final BlockBehaviors.StepOn callback) {
        behaviors.onStepOn = callback;
        return this;
    }

    public BlockBuilder onEntityInside(final BlockBehaviors.EntityInside callback) {
        behaviors.onEntityInside = callback;
        return this;
    }

    public BlockBuilder onFallOn(final BlockBehaviors.FallOn callback) {
        behaviors.onFallOn = callback;
        return this;
    }

    public BlockBuilder onNeighborChanged(final BlockBehaviors.NeighborChanged callback) {
        behaviors.onNeighborChanged = callback;
        return this;
    }

    public BlockBuilder onRandomTick(final BlockBehaviors.Tick callback) {
        behaviors.onRandomTick = callback;
        spec.randomTicks = true;
        return this;
    }

    public BlockBuilder onScheduledTick(final BlockBehaviors.Tick callback) {
        behaviors.onScheduledTick = callback;
        return this;
    }

    public BlockBuilder onAnimateTick(final BlockBehaviors.Tick callback) {
        behaviors.onAnimateTick = callback;
        return this;
    }

    public BlockBuilder signal(final BlockBehaviors.Signal callback) {
        behaviors.signal = callback;
        if (spec.redstonePower < 0) {
            spec.redstonePower = 0;
        }
        return this;
    }

    public BlockBuilder comparatorOutput(final BlockBehaviors.Comparator callback) {
        behaviors.comparator = callback;
        return this;
    }

    public BlockBuilder onProjectileHit(final BlockBehaviors.ProjectileHit callback) {
        behaviors.onProjectileHit = callback;
        return this;
    }

    public HotBlock register() {
        return registrar.apply(this);
    }

    private static int clampLight(final int level) {
        return Math.max(0, Math.min(15, level));
    }
}

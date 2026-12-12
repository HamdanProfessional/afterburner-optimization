package com.afterburner.loader.content.item;

import com.afterburner.loader.api.content.ItemSpec;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.DamageResistant;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.component.UseRemainder;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

public final class ItemComponents {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");

    private static final List<DataComponentType<?>> MANAGED = List.of(
            DataComponents.ITEM_NAME, DataComponents.MAX_STACK_SIZE, DataComponents.MAX_DAMAGE, DataComponents.DAMAGE,
            DataComponents.RARITY, DataComponents.DAMAGE_RESISTANT, DataComponents.ENCHANTMENT_GLINT_OVERRIDE,
            DataComponents.ENCHANTABLE, DataComponents.REPAIRABLE, DataComponents.USE_COOLDOWN, DataComponents.LORE,
            DataComponents.FOOD, DataComponents.CONSUMABLE, DataComponents.USE_REMAINDER, DataComponents.TOOL,
            DataComponents.WEAPON, DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.EQUIPPABLE,
            DataComponents.BLOCK_TRANSFORMER, DataComponents.COOKING_FUEL);

    private ItemComponents() {}

    public record Result(DataComponentMap components, Set<DataComponentType<?>> managed) {}

    public static Result build(final ItemSpec spec, final String nameKey, final String fallbackName,
                               final HolderLookup.@Nullable Provider provider,
                               final Function<String, Identifier> resolver) {
        final DataComponentMap.Builder out = DataComponentMap.builder();
        final java.util.Set<DataComponentType<?>> managed = com.google.common.collect.Sets.newIdentityHashSet();
        managed.addAll(MANAGED);

        out.set(DataComponents.ITEM_NAME, Component.translatableWithFallback(nameKey, fallbackName));
        out.set(DataComponents.RARITY, rarity(spec.rarity));
        if (spec.glint) {
            out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        if (spec.fireResistant) {
            out.set(DataComponents.DAMAGE_RESISTANT, new DamageResistant(tag(provider, Registries.DAMAGE_TYPE,
                    DamageTypeTags.IS_FIRE)));
        }
        if (spec.cooldownSeconds > 0) {
            out.set(DataComponents.USE_COOLDOWN, new UseCooldown(spec.cooldownSeconds));
        }
        if (!spec.tooltip.isEmpty()) {
            final List<Component> lines = new ArrayList<>();
            for (final String line : spec.tooltip) {
                lines.add(Component.literal(line));
            }
            out.set(DataComponents.LORE, new ItemLore(lines));
        }

        int durability = spec.durability;
        int enchantability = spec.enchantability;
        HolderSet<Item> repair = spec.repairItem != null ? items(provider, spec.repairItem, resolver) : null;

        if (spec.tool != null) {
            final ToolMaterial material = toolMaterial(spec.tool.tier);
            if (durability <= 0) {
                durability = spec.tool.durability > 0 ? spec.tool.durability : material.durability();
            }
            if (enchantability <= 0) {
                enchantability = material.enchantmentValue();
            }
            if (repair == null) {
                repair = tag(provider, Registries.ITEM, material.repairItems());
            }
            applyTool(out, spec.tool, material, provider);
        }

        if (spec.armor != null) {
            final ArmorType type = armorType(spec.armor.slot);
            if (durability <= 0) {
                durability = spec.armor.durability > 0 ? spec.armor.durability : type.getDurability(15);
            }
            if (enchantability <= 0) {
                enchantability = 9;
            }
            applyArmor(out, spec.armor, type, resolver);
        }

        if (durability > 0) {
            out.set(DataComponents.MAX_DAMAGE, durability);
            out.set(DataComponents.DAMAGE, 0);
            out.set(DataComponents.MAX_STACK_SIZE, 1);
        } else {
            out.set(DataComponents.MAX_STACK_SIZE, Math.max(1, Math.min(99, spec.maxStackSize)));
        }
        if (enchantability > 0) {
            out.set(DataComponents.ENCHANTABLE, new Enchantable(enchantability));
        }
        if (spec.burnTime > 0) {
            out.set(DataComponents.COOKING_FUEL, new CookingFuel(new ResolvableInt.Constant(spec.burnTime),
                    ResolvableFloat.fromKey(ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER)));
        }
        if (repair != null) {
            out.set(DataComponents.REPAIRABLE, new Repairable(repair));
        }

        if (spec.food != null) {
            applyFood(out, spec, provider, resolver);
        }

        if (spec.components != null) {
            for (final Map.Entry<String, JsonElement> entry : spec.components.entrySet()) {
                final DataComponentType<?> type = raw(out, entry.getKey(), entry.getValue(), provider);
                if (type != null) {
                    managed.add(type);
                }
            }
        }
        return new Result(out.build(), managed);
    }

    private static void applyTool(final DataComponentMap.Builder out, final ItemSpec.ToolSpec tool,
                                  final ToolMaterial material, final HolderLookup.@Nullable Provider provider) {
        final String type = tool.type == null ? "pickaxe" : tool.type.toLowerCase(Locale.ROOT);
        final float speed = tool.miningSpeed > 0 ? tool.miningSpeed : material.speed();
        final HolderSet<Block> incorrect = tag(provider, Registries.BLOCK, material.incorrectBlocksForDrops());
        float damageBaseline;
        float speedBaseline;
        Tool component;
        Weapon weapon;
        switch (type) {
            case "sword" -> {
                damageBaseline = 3.0F;
                speedBaseline = -2.4F;
                component = new Tool(List.of(
                        Tool.Rule.minesAndDrops(tag(provider, Registries.BLOCK, BlockTags.SWORD_EFFICIENT), 1.5F),
                        Tool.Rule.overrideSpeed(tag(provider, Registries.BLOCK, BlockTags.SWORD_INSTANTLY_MINES),
                                Float.MAX_VALUE)), 1.0F, 2, false);
                weapon = new Weapon(1);
            }
            case "shears" -> {
                damageBaseline = Float.NaN;
                speedBaseline = Float.NaN;
                component = ShearsItem.createToolProperties();
                weapon = null;
            }
            case "multitool" -> {
                damageBaseline = 4.0F;
                speedBaseline = -2.8F;
                component = new Tool(List.of(Tool.Rule.deniesDrops(incorrect),
                        Tool.Rule.minesAndDrops(tag(provider, Registries.BLOCK, BlockTags.MINEABLE_WITH_PICKAXE), speed),
                        Tool.Rule.minesAndDrops(tag(provider, Registries.BLOCK, BlockTags.MINEABLE_WITH_AXE), speed),
                        Tool.Rule.minesAndDrops(tag(provider, Registries.BLOCK, BlockTags.MINEABLE_WITH_SHOVEL), speed),
                        Tool.Rule.minesAndDrops(tag(provider, Registries.BLOCK, BlockTags.MINEABLE_WITH_HOE), speed)),
                        1.0F, 1, true);
                weapon = new Weapon(2, Math.max(0.0F, tool.disableBlocking));
            }
            default -> {
                final TagKey<Block> mines = switch (type) {
                    case "axe" -> BlockTags.MINEABLE_WITH_AXE;
                    case "shovel" -> BlockTags.MINEABLE_WITH_SHOVEL;
                    case "hoe" -> BlockTags.MINEABLE_WITH_HOE;
                    default -> BlockTags.MINEABLE_WITH_PICKAXE;
                };
                damageBaseline = switch (type) {
                    case "axe" -> 6.0F;
                    case "shovel" -> 1.5F;
                    case "hoe" -> 0.0F;
                    default -> 1.0F;
                };
                speedBaseline = switch (type) {
                    case "axe" -> -3.1F;
                    case "shovel" -> -3.0F;
                    case "hoe" -> -2.0F;
                    default -> -2.8F;
                };
                component = new Tool(List.of(Tool.Rule.deniesDrops(incorrect),
                        Tool.Rule.minesAndDrops(tag(provider, Registries.BLOCK, mines), speed)), 1.0F, 1, true);
                final float disable = tool.disableBlocking >= 0 ? tool.disableBlocking : ("axe".equals(type) ? 5.0F : 0.0F);
                weapon = new Weapon(2, disable);
            }
        }
        out.set(DataComponents.TOOL, component);
        if (weapon != null) {
            out.set(DataComponents.WEAPON, weapon);
        }
        final ResourceKey<BlockTransformer> transformer = switch (type) {
            case "axe" -> BlockTransformers.AXE;
            case "shovel" -> BlockTransformers.SHOVEL;
            case "hoe" -> BlockTransformers.HOE;
            default -> null;
        };
        if (transformer != null && provider != null) {
            provider.lookup(Registries.BLOCK_TRANSFORMER)
                    .flatMap(lookup -> lookup.get(transformer))
                    .ifPresent(holder -> out.set(DataComponents.BLOCK_TRANSFORMER, holder));
        }
        final float damage = !Float.isNaN(tool.attackDamage) ? tool.attackDamage
                : Float.isNaN(damageBaseline) ? Float.NaN : damageBaseline + material.attackDamageBonus();
        final float attackSpeed = !Float.isNaN(tool.attackSpeed) ? tool.attackSpeed : speedBaseline;
        if (!Float.isNaN(damage) || !Float.isNaN(attackSpeed)) {
            final ItemAttributeModifiers.Builder modifiers = ItemAttributeModifiers.builder();
            if (!Float.isNaN(damage)) {
                modifiers.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            }
            if (!Float.isNaN(attackSpeed)) {
                modifiers.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, attackSpeed,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            }
            out.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers.build());
        }
    }

    public static ToolMaterial toolMaterial(final String tier) {
        return switch (tier == null ? "iron" : tier.toLowerCase(Locale.ROOT)) {
            case "wood", "wooden" -> ToolMaterial.WOOD;
            case "stone" -> ToolMaterial.STONE;
            case "copper" -> ToolMaterial.COPPER;
            case "diamond" -> ToolMaterial.DIAMOND;
            case "gold", "golden" -> ToolMaterial.GOLD;
            case "netherite" -> ToolMaterial.NETHERITE;
            default -> ToolMaterial.IRON;
        };
    }

    private static void applyArmor(final DataComponentMap.Builder out, final ItemSpec.ArmorSpec armor,
                                   final ArmorType type, final Function<String, Identifier> resolver) {
        final EquipmentSlot slot = type.getSlot();
        final EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(slot);
        final Identifier modifierId = Identifier.withDefaultNamespace("armor." + type.getName());
        final ItemAttributeModifiers.Builder modifiers = ItemAttributeModifiers.builder();
        modifiers.add(Attributes.ARMOR, new AttributeModifier(modifierId, armor.defense,
                AttributeModifier.Operation.ADD_VALUE), group);
        modifiers.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(modifierId, armor.toughness,
                AttributeModifier.Operation.ADD_VALUE), group);
        if (armor.knockbackResistance > 0) {
            modifiers.add(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(modifierId, armor.knockbackResistance,
                    AttributeModifier.Operation.ADD_VALUE), group);
        }
        out.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers.build());

        final Equippable.Builder equippable = Equippable.builder(slot).setEquipSound(sound(armor.equipSound));
        if (armor.equipmentAsset != null && !armor.equipmentAsset.isBlank()) {
            final Identifier asset = Identifier.tryParse(armor.equipmentAsset);
            if (asset != null) {
                final ResourceKey<EquipmentAsset> key = ResourceKey.create(EquipmentAssets.ROOT_ID, asset);
                equippable.setAsset(key);
            }
        }
        out.set(DataComponents.EQUIPPABLE, equippable.build());
    }

    public static ArmorType armorType(final String slot) {
        return switch (slot == null ? "chest" : slot.toLowerCase(Locale.ROOT)) {
            case "head", "helmet" -> ArmorType.HELMET;
            case "legs", "leggings" -> ArmorType.LEGGINGS;
            case "feet", "boots" -> ArmorType.BOOTS;
            case "body" -> ArmorType.BODY;
            default -> ArmorType.CHESTPLATE;
        };
    }

    private static Holder<SoundEvent> sound(final String id) {
        if (id != null) {
            final Identifier parsed = Identifier.tryParse(id);
            if (parsed != null) {
                final Optional<Holder.Reference<SoundEvent>> holder = BuiltInRegistries.SOUND_EVENT.get(parsed);
                if (holder.isPresent()) {
                    return holder.get();
                }
                return Holder.direct(SoundEvent.createVariableRangeEvent(parsed));
            }
        }
        return SoundEvents.ARMOR_EQUIP_IRON;
    }

    private static void applyFood(final DataComponentMap.Builder out, final ItemSpec spec,
                                  final HolderLookup.@Nullable Provider provider,
                                  final Function<String, Identifier> resolver) {
        final ItemSpec.FoodSpec food = spec.food;
        final FoodProperties.Builder properties = new FoodProperties.Builder()
                .nutrition(Math.max(0, food.nutrition))
                .saturationModifier(food.saturation);
        if (food.alwaysEdible) {
            properties.alwaysEdible();
        }
        out.set(DataComponents.FOOD, properties.build());

        final Consumable.Builder consumable = food.drink ? Consumables.defaultDrink() : Consumables.defaultFood();
        consumable.consumeSeconds(Math.max(0.05F, food.eatSeconds));
        if (spec.useAnimation != null) {
            consumable.animation(useAnimation(spec.useAnimation));
        }
        for (final ItemSpec.EffectChance effect : food.effects) {
            final MobEffectInstance instance = effectInstance(effect, resolver);
            if (instance != null) {
                consumable.onConsume(new ApplyStatusEffectsConsumeEffect(instance, effect.chance));
            }
        }
        out.set(DataComponents.CONSUMABLE, consumable.build());
        if (food.convertsTo != null) {
            final Item remainder = item(resolver.apply(food.convertsTo));
            if (remainder != null) {
                out.set(DataComponents.USE_REMAINDER, new UseRemainder(new ItemStackTemplate(remainder)));
            }
        }
    }

    public static ItemUseAnimation useAnimation(final String name) {
        for (final ItemUseAnimation animation : ItemUseAnimation.values()) {
            if (animation.getSerializedName().equalsIgnoreCase(name)) {
                return animation;
            }
        }
        return ItemUseAnimation.NONE;
    }

    public static @Nullable MobEffectInstance effectInstance(final ItemSpec.EffectChance effect,
                                                             final Function<String, Identifier> resolver) {
        if (effect == null || effect.effect == null) {
            return null;
        }
        final Identifier id = com.afterburner.loader.content.ContentManager.get().resolveEffectId(effect.effect);
        if (id == null) {
            return null;
        }
        final Optional<Holder.Reference<MobEffect>> holder = BuiltInRegistries.MOB_EFFECT.get(id);
        return holder.map(h -> new MobEffectInstance(h, Math.max(1, effect.duration), Math.max(0, effect.amplifier)))
                .orElse(null);
    }

    private static Rarity rarity(final String name) {
        try {
            return Rarity.valueOf(name == null ? "COMMON" : name.toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            return Rarity.COMMON;
        }
    }

    private static @Nullable Item item(final @Nullable Identifier id) {
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.ITEM.get(id).map(Holder::value).orElse(null);
    }

    private static @Nullable HolderSet<Item> items(final HolderLookup.@Nullable Provider provider, final String value,
                                                  final Function<String, Identifier> resolver) {
        if (value.startsWith("#")) {
            final Identifier tag = Identifier.tryParse(value.substring(1));
            return tag == null ? null : tag(provider, Registries.ITEM, TagKey.create(Registries.ITEM, tag));
        }
        final Identifier id = resolver.apply(value);
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.ITEM.get(id).<HolderSet<Item>>map(HolderSet::direct).orElse(null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> HolderSet<T> tag(final HolderLookup.@Nullable Provider provider,
                                        final ResourceKey<? extends net.minecraft.core.Registry<? extends T>> registry,
                                        final TagKey<T> tag) {
        if (provider != null) {
            final Optional<? extends HolderLookup.RegistryLookup<T>> lookup = provider.lookup((ResourceKey) registry);
            if (lookup.isPresent()) {
                return lookup.get().getOrThrow(tag);
            }
        }
        final net.minecraft.core.Registry<T> builtIn = (net.minecraft.core.Registry<T>)
                BuiltInRegistries.REGISTRY.getValue((ResourceKey) registry);
        if (builtIn != null) {
            return builtIn.getOrThrow(tag);
        }
        return HolderSet.empty();
    }

    @SuppressWarnings("unchecked")
    private static @Nullable DataComponentType<?> raw(final DataComponentMap.Builder out, final String key,
                                                      final JsonElement value, final HolderLookup.@Nullable Provider provider) {
        final Identifier id = Identifier.tryParse(key);
        final DataComponentType<Object> type = id == null ? null
                : (DataComponentType<Object>) BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
        if (type == null || type.codec() == null) {
            LOGGER.warn("Unknown or non-persistent item component '{}'", key);
            return null;
        }
        final DataResult<Object> result = provider != null
                ? type.codecOrThrow().parse(RegistryOps.create(JsonOps.INSTANCE, provider), value)
                : type.codecOrThrow().parse(JsonOps.INSTANCE, value);
        final Optional<Object> parsed = result.resultOrPartial(error -> LOGGER.warn("Bad item component {}: {}", key, error));
        if (parsed.isEmpty()) {
            return null;
        }
        out.set(type, parsed.get());
        return type;
    }
}

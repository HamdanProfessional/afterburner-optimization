package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

public final class LegacyArmorMaterial {
    public static final ResourceKey<Registry<LegacyArmorMaterial>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("afterburner_loader", "legacy_armor_material"));
    private static final MappedRegistry<LegacyArmorMaterial> REGISTRY = new MappedRegistry<>(REGISTRY_KEY, Lifecycle.stable());
    private static final TagKey<Item> NO_REPAIR = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("afterburner_loader", "legacy_no_repair"));

    private final Map<ArmorType, Integer> defense;
    private final int enchantmentValue;
    private final Holder<SoundEvent> equipSound;
    private final Supplier<Ingredient> repairIngredient;
    private final List<Layer> layers;
    private final float toughness;
    private final float knockbackResistance;
    private volatile ArmorMaterial modern;

    public LegacyArmorMaterial(final Map<ArmorType, Integer> defense, final int enchantmentValue, final Holder<SoundEvent> equipSound,
            final Supplier<Ingredient> repairIngredient, final List<Layer> layers, final float toughness, final float knockbackResistance) {
        this.defense = defense;
        this.enchantmentValue = enchantmentValue;
        this.equipSound = equipSound;
        this.repairIngredient = repairIngredient;
        this.layers = layers;
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
    }

    static LegacyArmorMaterial of(final ArmorMaterial modern) {
        final LegacyArmorMaterial material = new LegacyArmorMaterial(modern.defense(), modern.enchantmentValue(), modern.equipSound(),
                () -> tagIngredient(modern.repairIngredient()), List.of(new Layer(modern.assetId().identifier())), modern.toughness(),
                modern.knockbackResistance());
        material.modern = modern;
        return material;
    }

    private static Ingredient tagIngredient(final TagKey<Item> tag) {
        return Ingredient.of(BuiltInRegistries.ITEM.get(tag).map(named -> (HolderSet<Item>) named)
                .orElseGet(() -> HolderSet.emptyNamed(BuiltInRegistries.ITEM, tag)));
    }

    public static ResourceKey<Registry<LegacyArmorMaterial>> registryKey() {
        return REGISTRY_KEY;
    }

    public static Registry<LegacyArmorMaterial> registry() {
        return REGISTRY;
    }

    static Holder<LegacyArmorMaterial> register(final Identifier id, final Supplier<?> supplier) {
        synchronized (REGISTRY) {
            final ResourceKey<LegacyArmorMaterial> key = ResourceKey.create(REGISTRY_KEY, id);
            final java.util.Optional<Holder.Reference<LegacyArmorMaterial>> known = REGISTRY.get(key);
            if (known.isPresent()) {
                return known.get();
            }
            return Registry.registerForHolder(REGISTRY, key, (LegacyArmorMaterial) supplier.get());
        }
    }

    public Map<ArmorType, Integer> defense() {
        return defense;
    }

    public int getDefense(final ArmorType type) {
        return defense.getOrDefault(type, 0);
    }

    public int enchantmentValue() {
        return enchantmentValue;
    }

    public Holder<SoundEvent> equipSound() {
        return equipSound;
    }

    public Supplier<Ingredient> repairIngredient() {
        return repairIngredient;
    }

    public List<Layer> layers() {
        return layers;
    }

    public float toughness() {
        return toughness;
    }

    public float knockbackResistance() {
        return knockbackResistance;
    }

    public ArmorMaterial modern() {
        ArmorMaterial made = modern;
        if (made == null) {
            final Identifier asset = layers.isEmpty() ? Identifier.withDefaultNamespace("iron") : layers.get(0).assetName;
            made = new ArmorMaterial(0, defense, enchantmentValue, equipSound, toughness, knockbackResistance, NO_REPAIR,
                    ResourceKey.create(EquipmentAssets.ROOT_ID, asset));
            modern = made;
        }
        return made;
    }

    static Item.Properties armorProperties(final Holder<LegacyArmorMaterial> holder, final ArmorType type, final Item.Properties properties) {
        final LegacyArmorMaterial material = holder.value();
        final ArmorMaterial game = material.modern();
        properties.attributes(game.createAttributes(type)).component(DataComponents.EQUIPPABLE,
                Equippable.builder(type.getSlot()).setEquipSound(material.equipSound).setAsset(game.assetId()).build());
        if (material.enchantmentValue > 0) {
            properties.enchantable(material.enchantmentValue);
        }
        if (game.repairIngredient() != NO_REPAIR) {
            properties.repairable(game.repairIngredient());
        } else {
            properties.delayedComponent(DataComponents.REPAIRABLE, lookup -> {
                try {
                    return new Repairable(HolderSet.direct(material.repairIngredient.get().items().toList()));
                } catch (final RuntimeException | LinkageError e) {
                    return new Repairable(HolderSet.direct());
                }
            });
        }
        return properties;
    }

    public static final class Layer {
        private final Identifier assetName;
        private final String suffix;
        private final boolean dyeable;

        public Layer(final Identifier assetName, final String suffix, final boolean dyeable) {
            this.assetName = assetName;
            this.suffix = suffix;
            this.dyeable = dyeable;
        }

        public Layer(final Identifier assetName) {
            this(assetName, "", false);
        }

        public Identifier texture(final boolean innerModel) {
            return assetName.withPath(path -> "textures/models/armor/" + path + "_layer_" + (innerModel ? 2 : 1) + suffix + ".png");
        }

        public boolean dyeable() {
            return dyeable;
        }
    }
}

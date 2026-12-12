package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public interface LegacyTier {
    int getUses();

    float getSpeed();

    float getAttackDamageBonus();

    TagKey<Block> getIncorrectBlocksForDrops();

    int getEnchantmentValue();

    Ingredient getRepairIngredient();

    default Tool createToolProperties(final TagKey<Block> mineable) {
        return tool(this, mineable, 1, true);
    }

    @SuppressWarnings("unchecked")
    static HolderSet<Block> blocks(final TagKey<Block> tag) {
        final TagKey<Block> actual = tag == null ? emptyBlockTag() : tag;
        return BuiltInRegistries.BLOCK.get(actual).map(set -> (HolderSet<Block>) set)
                .orElseGet(() -> HolderSet.emptyNamed(BuiltInRegistries.BLOCK, actual));
    }

    static TagKey<Block> emptyBlockTag() {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("afterburner_loader", "legacy_no_blocks"));
    }

    static TagKey<net.minecraft.world.item.Item> noRepairTag() {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("afterburner_loader", "legacy_no_repair"));
    }

    @SuppressWarnings("unchecked")
    static Ingredient ingredient(final TagKey<net.minecraft.world.item.Item> tag) {
        final TagKey<net.minecraft.world.item.Item> actual = tag == null ? noRepairTag() : tag;
        return Ingredient.of(BuiltInRegistries.ITEM.get(actual).map(set -> (HolderSet<net.minecraft.world.item.Item>) set)
                .orElseGet(() -> HolderSet.emptyNamed(BuiltInRegistries.ITEM, actual)));
    }

    static Tool tool(final LegacyTier tier, final TagKey<Block> mineable, final int damagePerBlock,
            final boolean canDestroyBlocksInCreative) {
        return new Tool(List.of(Tool.Rule.deniesDrops(blocks(tier.getIncorrectBlocksForDrops())),
                Tool.Rule.minesAndDrops(blocks(mineable), tier.getSpeed())), 1.0F, damagePerBlock,
                canDestroyBlocksInCreative);
    }

    static Tool swordTool(final LegacyTier tier) {
        return new Tool(List.of(
                Tool.Rule.minesAndDrops(HolderSet.direct(Blocks.COBWEB.builtInRegistryHolder()), 15.0F),
                Tool.Rule.overrideSpeed(blocks(BlockTags.SWORD_EFFICIENT), 1.5F)), 1.0F, 2, false);
    }

    static net.minecraft.world.item.Item.Properties common(final LegacyTier tier,
            final net.minecraft.world.item.Item.Properties properties) {
        properties.durability(tier.getUses());
        final TagKey<net.minecraft.world.item.Item> repair = repairTag(tier);
        if (!repair.equals(noRepairTag())) {
            properties.repairable(repair);
        }
        if (tier.getEnchantmentValue() > 0) {
            properties.enchantable(tier.getEnchantmentValue());
        }
        return properties;
    }

    static TagKey<net.minecraft.world.item.Item> repairTag(final LegacyTier tier) {
        try {
            final Ingredient ingredient = tier.getRepairIngredient();
            if (ingredient != null) {
                final Optional<TagKey<net.minecraft.world.item.Item>> tag = ingredientValues(ingredient).unwrapKey();
                if (tag.isPresent()) {
                    return tag.get();
                }
            }
        } catch (final RuntimeException | LinkageError e) {
        }
        return noRepairTag();
    }

    @SuppressWarnings("unchecked")
    private static HolderSet<net.minecraft.world.item.Item> ingredientValues(final Ingredient ingredient) {
        try {
            return (HolderSet<net.minecraft.world.item.Item>) IngredientValues.FIELD.get(ingredient);
        } catch (final IllegalAccessException | RuntimeException e) {
            return HolderSet.empty();
        }
    }

    final class IngredientValues {
        static final java.lang.reflect.Field FIELD = find();

        private IngredientValues() {
        }

        private static java.lang.reflect.Field find() {
            try {
                final java.lang.reflect.Field field = Ingredient.class.getDeclaredField("values");
                field.setAccessible(true);
                return field;
            } catch (final NoSuchFieldException | RuntimeException e) {
                throw new IllegalStateException("Ingredient.values is gone", e);
            }
        }
    }

    static ToolMaterial modern(final LegacyTier tier) {
        if (tier instanceof LegacyTiers vanilla) {
            return vanilla.material();
        }
        return new ToolMaterial(tier.getIncorrectBlocksForDrops(), tier.getUses(), tier.getSpeed(),
                tier.getAttackDamageBonus(), tier.getEnchantmentValue(), repairTag(tier));
    }

    static Tool.Rule deniesDrops(final TagKey<Block> tag) {
        return Tool.Rule.deniesDrops(blocks(tag));
    }

    static Tool.Rule minesAndDrops(final TagKey<Block> tag, final float speed) {
        return Tool.Rule.minesAndDrops(blocks(tag), speed);
    }

    static Tool.Rule overrideSpeed(final TagKey<Block> tag, final float speed) {
        return Tool.Rule.overrideSpeed(blocks(tag), speed);
    }

    static Tool.Rule minesAndDrops(final List<Block> blocks, final float speed) {
        return Tool.Rule.minesAndDrops(HolderSet.direct(blocks.stream().map(Block::builtInRegistryHolder).toList()), speed);
    }

    static Tool.Rule overrideSpeed(final List<Block> blocks, final float speed) {
        return Tool.Rule.overrideSpeed(HolderSet.direct(blocks.stream().map(Block::builtInRegistryHolder).toList()), speed);
    }

    static Tool newTool(final List<Tool.Rule> rules, final float defaultMiningSpeed, final int damagePerBlock) {
        return new Tool(rules, defaultMiningSpeed, damagePerBlock, true);
    }
}

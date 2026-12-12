package com.afterburner.loader.legacy.runtime;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

public enum LegacyTiers implements LegacyTier {
    WOOD,
    STONE,
    IRON,
    DIAMOND,
    GOLD,
    NETHERITE;

    ToolMaterial material() {
        return switch (this) {
            case WOOD -> ToolMaterial.WOOD;
            case STONE -> ToolMaterial.STONE;
            case IRON -> ToolMaterial.IRON;
            case DIAMOND -> ToolMaterial.DIAMOND;
            case GOLD -> ToolMaterial.GOLD;
            case NETHERITE -> ToolMaterial.NETHERITE;
        };
    }

    @Override
    public int getUses() {
        return material().durability();
    }

    @Override
    public float getSpeed() {
        return material().speed();
    }

    @Override
    public float getAttackDamageBonus() {
        return material().attackDamageBonus();
    }

    @Override
    public TagKey<Block> getIncorrectBlocksForDrops() {
        return switch (this) {
            case WOOD -> BlockTags.INCORRECT_FOR_WOODEN_TOOL;
            case STONE -> BlockTags.INCORRECT_FOR_STONE_TOOL;
            case IRON -> BlockTags.INCORRECT_FOR_IRON_TOOL;
            case DIAMOND -> BlockTags.INCORRECT_FOR_DIAMOND_TOOL;
            case GOLD -> BlockTags.INCORRECT_FOR_GOLD_TOOL;
            case NETHERITE -> BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        };
    }

    @Override
    public int getEnchantmentValue() {
        return material().enchantmentValue();
    }

    @Override
    public Ingredient getRepairIngredient() {
        return LegacyTier.ingredient(material().repairItems());
    }
}

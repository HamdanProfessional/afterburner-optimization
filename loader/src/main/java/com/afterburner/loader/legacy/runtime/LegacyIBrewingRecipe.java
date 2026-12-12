package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.item.ItemStack;

public interface LegacyIBrewingRecipe {
    boolean isInput(ItemStack input);

    boolean isIngredient(ItemStack ingredient);

    ItemStack getOutput(ItemStack input, ItemStack ingredient);
}

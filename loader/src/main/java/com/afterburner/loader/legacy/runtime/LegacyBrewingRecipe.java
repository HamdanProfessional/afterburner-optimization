package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public class LegacyBrewingRecipe implements LegacyIBrewingRecipe {
    private final Ingredient input;
    private final Ingredient ingredient;
    private final ItemStack output;

    public LegacyBrewingRecipe(final Ingredient input, final Ingredient ingredient, final ItemStack output) {
        this.input = input;
        this.ingredient = ingredient;
        this.output = output;
    }

    @Override
    public boolean isInput(final ItemStack stack) {
        return input.test(stack);
    }

    @Override
    public boolean isIngredient(final ItemStack stack) {
        return ingredient.test(stack);
    }

    @Override
    public ItemStack getOutput(final ItemStack inputStack, final ItemStack ingredientStack) {
        return isInput(inputStack) && isIngredient(ingredientStack) ? output.copy() : ItemStack.EMPTY;
    }

    public Ingredient getInput() {
        return input;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public ItemStack getOutput() {
        return output;
    }
}

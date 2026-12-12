package com.afterburner.loader.content.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

public final class RemovedRecipe implements Recipe<RecipeInput> {
    public static final RecipeType<RemovedRecipe> TYPE = new RecipeType<>() {
        @Override
        public String toString() {
            return "afterburner_loader:removed";
        }
    };
    public static final RecipeSerializer<RemovedRecipe> SERIALIZER = new RecipeSerializer<>(
            MapCodec.unit(RemovedRecipe::new), StreamCodec.of((buffer, recipe) -> {}, buffer -> new RemovedRecipe()));

    private RemovedRecipe() {}

    @Override
    public boolean matches(final RecipeInput input, final Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(final RecipeInput input) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public RecipeSerializer<RemovedRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public RecipeType<RemovedRecipe> getType() {
        return TYPE;
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }
}

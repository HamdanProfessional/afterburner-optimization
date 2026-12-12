package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.display.RecipeDisplay;

public class LegacyRecipeBookComponent extends RecipeBookComponent<RecipeBookMenu> {
    public LegacyRecipeBookComponent() {
        super(null, List.of());
    }

    @Override
    protected WidgetSprites getFilterButtonTextures() {
        return LegacyGuiHooks3.filterButtonTextures(this);
    }

    @Override
    protected Component getRecipeFilterName() {
        return LegacyGuiHooks3.recipeFilterName(this);
    }

    @Override
    protected boolean isCraftingSlot(final Slot slot) {
        return true;
    }

    @Override
    protected void selectMatchingRecipes(final RecipeCollection collection, final StackedItemContents contents) {
    }

    @Override
    protected void fillGhostRecipe(final GhostSlots slots, final RecipeDisplay display, final ContextMap context) {
    }
}

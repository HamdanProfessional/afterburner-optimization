package com.afterburner.loader.api.content;

import com.google.gson.JsonObject;

public interface Recipes {
    ShapedRecipeBuilder shaped(String name, String result, int count);

    void shapeless(String name, String result, int count, String... ingredients);

    void smelting(String name, String input, String result, float experience, int cookTicks);

    void blasting(String name, String input, String result, float experience, int cookTicks);

    void smoking(String name, String input, String result, float experience, int cookTicks);

    void campfire(String name, String input, String result, float experience, int cookTicks);

    void stonecutting(String name, String input, String result, int count);

    void smithing(String name, String template, String base, String addition, String result);

    void raw(String name, JsonObject json);

    void remove(String recipeId);

    interface ShapedRecipeBuilder {
        ShapedRecipeBuilder pattern(String... rows);

        ShapedRecipeBuilder key(char symbol, String itemOrTag);

        ShapedRecipeBuilder category(String category);

        ShapedRecipeBuilder group(String group);

        void register();
    }
}

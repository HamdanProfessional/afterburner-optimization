package com.afterburner.loader.legacy.runtime;

import java.util.Collection;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public interface LegacyIngredientValue {
    Ingredient ingredient();

    default Collection<ItemStack> getItems() {
        return ingredient().items().map(ItemStack::new).toList();
    }

    record TagValue(TagKey<Item> tag) implements LegacyIngredientValue {
        @Override
        public Ingredient ingredient() {
            return Ingredient.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(tag)
                    .map(named -> (net.minecraft.core.HolderSet<Item>) named)
                    .orElseGet(() -> net.minecraft.core.HolderSet.emptyNamed(net.minecraft.core.registries.BuiltInRegistries.ITEM, tag)));
        }
    }

    record ItemValue(ItemStack item) implements LegacyIngredientValue {
        @Override
        public Ingredient ingredient() {
            return Ingredient.of(item.getItem());
        }
    }
}

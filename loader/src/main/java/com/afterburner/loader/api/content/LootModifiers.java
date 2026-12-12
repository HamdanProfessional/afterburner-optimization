package com.afterburner.loader.api.content;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.List;

public interface LootModifiers {
    void add(String tablePattern, String itemId, int min, int max, float chance);

    void remove(String tablePattern, String itemId);

    void replace(String tablePattern, String fromItem, String toItem);

    void modify(String tablePattern, LootRule rule);

    @FunctionalInterface
    interface LootRule {
        void apply(List<ItemStack> drops, LootContext context);
    }
}

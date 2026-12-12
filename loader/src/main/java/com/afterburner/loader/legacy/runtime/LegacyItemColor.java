package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.item.ItemStack;

@FunctionalInterface
public interface LegacyItemColor {
    int getColor(ItemStack stack, int tintIndex);
}

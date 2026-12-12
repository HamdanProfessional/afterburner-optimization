package com.afterburner.loader.legacy.runtime;

import java.util.Map;

import com.mojang.serialization.Codec;

import net.minecraft.world.item.ItemStack;

public interface LegacyItemSubPredicate {
    Codec<Map<Type<?>, LegacyItemSubPredicate>> CODEC = null;

    boolean matches(ItemStack stack);

    record Type<T extends LegacyItemSubPredicate>(Codec<T> codec) {
    }
}

package com.afterburner.loader.api.content;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.Optional;

public interface HotEnchantment {
    Identifier id();

    Optional<Holder<Enchantment>> holder();

    default boolean isActive() {
        return holder().isPresent();
    }

    int level(ItemStack stack);

    int level(LivingEntity entity);

    boolean enchant(ItemStack stack, int level);
}

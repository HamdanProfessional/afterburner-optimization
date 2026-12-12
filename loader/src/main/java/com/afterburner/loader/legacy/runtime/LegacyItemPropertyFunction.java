package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

@FunctionalInterface
public interface LegacyItemPropertyFunction {
    float call(ItemStack stack, ClientLevel level, LivingEntity entity, int seed);
}

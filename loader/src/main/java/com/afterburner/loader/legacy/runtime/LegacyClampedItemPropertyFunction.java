package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

@FunctionalInterface
public interface LegacyClampedItemPropertyFunction extends LegacyItemPropertyFunction {
    @Override
    default float call(final ItemStack stack, final ClientLevel level, final LivingEntity entity, final int seed) {
        return Mth.clamp(unclampedCall(stack, level, entity, seed), 0.0F, 1.0F);
    }

    float unclampedCall(ItemStack stack, ClientLevel level, LivingEntity entity, int seed);
}

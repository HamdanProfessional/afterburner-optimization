package com.afterburner.loader.legacy.runtime;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

public interface LegacySaddleable {
    boolean isSaddleable();

    void equipSaddle(ItemStack stack, SoundSource source);

    default SoundEvent getSaddleSoundEvent() {
        return SoundEvents.HORSE_SADDLE.value();
    }

    boolean isSaddled();
}

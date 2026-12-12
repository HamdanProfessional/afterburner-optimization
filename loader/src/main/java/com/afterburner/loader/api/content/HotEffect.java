package com.afterburner.loader.api.content;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public interface HotEffect {
    Identifier id();

    Identifier slotId();

    Holder<MobEffect> holder();

    MobEffectInstance instance(int durationTicks, int amplifier);

    boolean apply(LivingEntity entity, int durationTicks, int amplifier);

    EffectSpec spec();

    boolean isBound();
}

package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public interface LegacyMobEffectFogFunction {
    Holder<MobEffect> getMobEffect();

    void setupFog(LegacyFogData fogData, LivingEntity entity, MobEffectInstance instance, float partialTick,
            float renderDistance);

    default boolean isEnabled(final LivingEntity entity, final float partialTick) {
        return entity.hasEffect(getMobEffect());
    }

    default float getModifiedVoidDarkness(final LivingEntity entity, final MobEffectInstance instance,
            final float partialTick, final float voidDarkness) {
        float darkness = voidDarkness;
        final MobEffectInstance effect = entity.getEffect(getMobEffect());
        if (effect != null) {
            darkness = effect.endsWithin(19) ? 1.0F - (float) effect.getDuration() / 20.0F : 0.0F;
        }
        return darkness;
    }
}

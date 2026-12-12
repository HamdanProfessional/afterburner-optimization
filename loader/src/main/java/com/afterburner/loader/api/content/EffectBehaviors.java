package com.afterburner.loader.api.content;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class EffectBehaviors {
    public Tick onTick;
    public Applied onApplied;
    public Hurt onHurt;
    public Instant onInstant;

    public EffectBehaviors() {}

    @FunctionalInterface
    public interface Tick {
        boolean tick(ServerLevel level, LivingEntity entity, int amplifier);
    }

    @FunctionalInterface
    public interface Applied {
        void applied(LivingEntity entity, int amplifier);
    }

    @FunctionalInterface
    public interface Hurt {
        void hurt(ServerLevel level, LivingEntity entity, int amplifier, DamageSource source, float damage);
    }

    @FunctionalInterface
    public interface Instant {
        void apply(ServerLevel level, Entity source, Entity indirectSource, LivingEntity target,
                   int amplifier, double proximity);
    }
}

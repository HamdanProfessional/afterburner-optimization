package com.afterburner.mixin.explosion;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityBasedExplosionDamageCalculator.class)
public interface EntityCalculatorAccessor {
	@Accessor("source")
	Entity afterburner$source();
}

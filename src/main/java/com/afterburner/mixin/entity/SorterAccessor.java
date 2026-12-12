package com.afterburner.mixin.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityAINearestAttackableTarget.Sorter.class)
public interface SorterAccessor {
	@Accessor("entity")
	Entity ab$entity();
}

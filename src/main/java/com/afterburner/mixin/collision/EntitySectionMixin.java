package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.HardEntities;
import com.afterburner.collision.HardEntityCount;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntitySection.class)
public abstract class EntitySectionMixin<T extends EntityAccess> implements HardEntityCount {
	@Unique
	private int afterburner$hard;

	@ModifyVariable(method = "add", at = @At("HEAD"), argsOnly = true)
	private T afterburner$onAdd(T entity) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return entity;
		if (entity instanceof Entity e && HardEntities.isHard(e)) afterburner$hard++;
		return entity;
	}

	@ModifyReturnValue(method = "remove", at = @At("RETURN"))
	private boolean afterburner$onRemove(boolean removed, @Local(argsOnly = true) T entity) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return removed;
		if (removed && entity instanceof Entity e && HardEntities.isHard(e)) afterburner$hard--;
		return removed;
	}

	@Override
	public int afterburner$hardEntities() {
		return afterburner$hard;
	}
}

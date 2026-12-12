package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperSearch;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntitySection.class)
public abstract class HopperSectionMixin<T extends EntityAccess> implements HopperSearch.Count {
	@Unique
	private int afterburner$containers;

	@ModifyVariable(method = "add", at = @At("HEAD"), argsOnly = true)
	private T afterburner$onAdd(T entity) {
		if (MixinFailures.failed(Features.FAST_HOPPERS)) return entity;
		if (HopperSearch.holdsItems(entity)) afterburner$containers++;
		return entity;
	}

	@ModifyReturnValue(method = "remove", at = @At("RETURN"))
	private boolean afterburner$onRemove(boolean removed, @Local(argsOnly = true) T entity) {
		if (MixinFailures.failed(Features.FAST_HOPPERS)) return removed;
		if (removed && HopperSearch.holdsItems(entity)) afterburner$containers--;
		return removed;
	}

	@Override
	public int afterburner$containers() {
		return afterburner$containers;
	}
}

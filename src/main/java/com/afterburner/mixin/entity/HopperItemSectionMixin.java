package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperContainers;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntitySection.class)
public abstract class HopperItemSectionMixin<T extends EntityAccess> implements HopperContainers.ItemCount {
	@Unique
	private int afterburner$items;

	@ModifyVariable(method = "add", at = @At("HEAD"), argsOnly = true)
	private T afterburner$onAdd(T entity) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return entity;
		if (HopperContainers.isItem(entity)) afterburner$items++;
		return entity;
	}

	@ModifyReturnValue(method = "remove", at = @At("RETURN"))
	private boolean afterburner$onRemove(boolean removed, @Local(argsOnly = true) T entity) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return removed;
		if (removed && HopperContainers.isItem(entity)) afterburner$items--;
		return removed;
	}

	@Override
	public int afterburner$items() {
		return afterburner$items;
	}
}

package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperContainers;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntitySection.class)
public abstract class HopperItemSectionMixin<T extends EntityAccess> implements HopperContainers.ItemCount {
	@Unique
	private int afterburner$items;

	@Inject(method = "add", at = @At("HEAD"))
	private void afterburner$onAdd(T entity, CallbackInfo ci) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return;
		if (HopperContainers.isItem(entity)) afterburner$items++;
	}

	@Inject(method = "remove", at = @At("RETURN"))
	private void afterburner$onRemove(T entity, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return;
		if (cir.getReturnValueZ() && HopperContainers.isItem(entity)) afterburner$items--;
	}

	@Override
	public int afterburner$items() {
		return afterburner$items;
	}
}

package com.afterburner.mixin.entity;

import com.afterburner.entity.EntityCounts;
import com.afterburner.entity.SectionCounts;
import net.minecraft.entity.Entity;
import net.minecraft.util.ClassInheritanceMultiMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClassInheritanceMultiMap.class)
public abstract class SectionCountsMixin implements EntityCounts {
	@Unique
	private int ab$inventories;
	@Unique
	private int ab$items;
	@Unique
	private int ab$colliders;

	@Inject(method = "add", at = @At("RETURN"), remap = false)
	private void ab$added(Object value, CallbackInfoReturnable<Boolean> cir) {
		if (value instanceof Entity) ab$change(value, 1);
	}

	@Inject(method = "remove", at = @At("RETURN"), remap = false)
	private void ab$removed(Object value, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && value instanceof Entity) ab$change(value, -1);
	}

	@Unique
	private void ab$change(Object value, int by) {
		int kinds = SectionCounts.kinds(value.getClass());
		if (kinds == 0) return;
		if ((kinds & SectionCounts.INVENTORY) != 0) ab$inventories += by;
		if ((kinds & SectionCounts.ITEM) != 0) ab$items += by;
		if ((kinds & SectionCounts.COLLIDES) != 0) ab$colliders += by;
	}

	@Override
	public int ab$count(int kind) {
		switch (kind) {
			case SectionCounts.INVENTORY:
				return ab$inventories;
			case SectionCounts.ITEM:
				return ab$items;
			default:
				return ab$colliders;
		}
	}
}

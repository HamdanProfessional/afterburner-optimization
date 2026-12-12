package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperContainers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

@Mixin(ItemEntity.class)
public abstract class ItemMergeMixin {
	@WrapOperation(method = "mergeWithNeighbours", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
	private <T extends Entity> List<T> afterburner$sameKindOnly(Level level, Class<T> type, AABB box, Predicate<? super T> filter, Operation<List<T>> original) {
		if (MixinFailures.failed(Features.FAST_ITEM_MERGE)) return original.call(level, type, box, filter);
		if (HopperContainers.itemsAtMost(level, box, 1)) return new ArrayList<>();
		Item kind = ((ItemEntity) (Object) this).getItem().getItem();
		Predicate<T> sameKind = entity -> ((ItemEntity) entity).getItem().getItem() == kind && filter.test(entity);
		return original.call(level, type, box, sameKind);
	}
}

package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.DimensionItems;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

@Mixin(ItemEntity.class)
public abstract class ItemDimensionMixin {
	@Unique
	private int afterburner$lifespan = DimensionItems.VANILLA_LIFETIME;
	@Unique
	private boolean afterburner$lifespanSet;

	@Inject(method = "tick", at = @At("HEAD"))
	private void afterburner$dimensionLifespan(CallbackInfo ci) {
		if (MixinFailures.failed(Features.DIMENSION_ITEMS)) return;
		if (afterburner$lifespanSet) return;
		afterburner$lifespanSet = true;
		ItemEntity self = (ItemEntity) (Object) this;
		if (self.level().isClientSide) return;
		afterburner$lifespan = DimensionItems.lifetime(self.level());
		int limit = DimensionItems.itemsPerChunk(self.level());
		if (limit > 0) DimensionItems.enforceLimit(self, limit);
	}

	@ModifyExpressionValue(method = {"tick", "isMergable"}, at = @At(value = "CONSTANT", args = "intValue=6000"))
	private int afterburner$lifetime(int vanilla) {
		if (MixinFailures.failed(Features.DIMENSION_ITEMS) || vanilla != DimensionItems.VANILLA_LIFETIME) return vanilla;
		return afterburner$lifespan != 0 ? afterburner$lifespan : vanilla;
	}

	@WrapOperation(method = "mergeWithNeighbours", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
	private AABB afterburner$mergeRadius(AABB box, double x, double y, double z, Operation<AABB> original) {
		if (MixinFailures.failed(Features.DIMENSION_ITEMS)) return original.call(box, x, y, z);
		double radius = DimensionItems.mergeRadius(((ItemEntity) (Object) this).level());
		return original.call(box, radius, y, radius);
	}
}

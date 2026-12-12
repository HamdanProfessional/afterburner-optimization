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
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
		if (self.level().isClientSide()) return;
		afterburner$lifespan = DimensionItems.lifetime(self.level());
		int limit = DimensionItems.itemsPerChunk(self.level());
		if (limit > 0) DimensionItems.enforceLimit(self, limit);
	}

	@ModifyConstant(method = "tick", constant = @Constant(intValue = DimensionItems.VANILLA_LIFETIME))
	private int afterburner$lifespanInTick(int vanilla) {
		return MixinFailures.failed(Features.DIMENSION_ITEMS) ? vanilla : afterburner$lifespan;
	}

	@ModifyConstant(method = "isMergable", constant = @Constant(intValue = DimensionItems.VANILLA_LIFETIME))
	private int afterburner$lifespanInMerge(int vanilla) {
		return MixinFailures.failed(Features.DIMENSION_ITEMS) ? vanilla : afterburner$lifespan;
	}

	@WrapOperation(method = "mergeWithNeighbours", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
	private AABB afterburner$mergeRadius(AABB box, double x, double y, double z, Operation<AABB> original) {
		if (MixinFailures.failed(Features.DIMENSION_ITEMS)) return original.call(box, x, y, z);
		double radius = DimensionItems.mergeRadius(((ItemEntity) (Object) this).level());
		return original.call(box, radius, y, radius);
	}
}

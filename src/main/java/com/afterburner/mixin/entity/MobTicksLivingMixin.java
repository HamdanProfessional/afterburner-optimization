package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class MobTicksLivingMixin {
	@WrapOperation(method = "tryAddFrost",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getBlockStateOnLegacy()Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState afterburner$frozenFirst(LivingEntity self, Operation<BlockState> original) {
		if (MixinFailures.failed(Features.FAST_MOB_TICKS)) return original.call(self);
		return self.getTicksFrozen() > 0 ? original.call(self) : Blocks.AIR.defaultBlockState();
	}
}

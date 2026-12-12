package com.afterburner.mixin.entity;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.entity.EpChecks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class EpClimbMixin {
	@WrapOperation(method = "onClimbable", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/tags/TagKey;)Z"))
	private boolean afterburner$climbable(BlockState state, TagKey<Block> tag, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.ENTITY_CHECKS)) return original.call(state, tag);
		return EpChecks.climbable(state);
	}
}

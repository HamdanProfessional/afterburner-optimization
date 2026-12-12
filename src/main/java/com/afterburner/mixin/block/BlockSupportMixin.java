package com.afterburner.mixin.block;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.block.SupportMemo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
public abstract class BlockSupportMixin {
	@WrapOperation(
			method = "<init>",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/SupportType;isSupporting(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
	private boolean afterburner$memo(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction face, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_BLOCK_SETUP)) return original.call(type, state, level, pos, face);
		return SupportMemo.isSupporting(type, state, level, pos, face, original);
	}
}

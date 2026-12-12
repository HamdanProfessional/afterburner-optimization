package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.FluidSpread;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(FlowingFluid.class)
public abstract class FluidSpreadMixin {
	@WrapMethod(method = "getSpread")
	private Map<Direction, FluidState> afterburner$remembering(ServerLevel level, BlockPos pos, BlockState state, Operation<Map<Direction, FluidState>> original) {
		if (MixinFailures.failed(Features.FAST_FLUIDS)) return original.call(level, pos, state);
		FluidSpread.Memo outer = FluidSpread.start(level, pos);
		try {
			return original.call(level, pos, state);
		} finally {
			FluidSpread.end(outer);
		}
	}

	@WrapOperation(method = "getNewLiquid", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState afterburner$rememberedState(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
		if (MixinFailures.failed(Features.FAST_FLUIDS)) return original.call(level, pos);
		FluidSpread.Memo memo = FluidSpread.current();
		int index = memo == null ? -1 : memo.stateIndex(level, pos);
		if (index == -1) return original.call(level, pos);
		BlockState state = memo.state(index);
		if (state == null) {
			state = original.call(level, pos);
			memo.state(index, state);
		} else if (FluidSpread.CHECK) {
			FluidSpread.compared(state, original.call(level, pos), pos.immutable());
		}
		return state;
	}

	@Inject(method = "getSlopeDistance", at = @At("HEAD"), cancellable = true)
	private void afterburner$rememberedSlope(LevelReader level, BlockPos pos, int pass, Direction from, BlockState state, @Coerce Object context,
			CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_FLUIDS)) return;
		FluidSpread.Memo memo = FluidSpread.current();
		if (memo == null) return;
		int key = memo.slopeKey(pos, pass, from);
		if (key == -1) return;
		int distance = memo.slope(key);
		if (distance != Integer.MIN_VALUE) cir.setReturnValue(distance);
	}

	@ModifyReturnValue(method = "getSlopeDistance", at = @At("RETURN"))
	private int afterburner$rememberSlope(int distance, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) int pass, @Local(argsOnly = true) Direction from) {
		if (MixinFailures.failed(Features.FAST_FLUIDS)) return distance;
		FluidSpread.Memo memo = FluidSpread.current();
		if (memo == null) return distance;
		int key = memo.slopeKey(pos, pass, from);
		if (key != -1) memo.slope(key, distance);
		return distance;
	}

	@WrapOperation(method = "getSlopeDistance", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canPassThrough(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Z"))
	private boolean afterburner$rememberedPass(FlowingFluid self, BlockGetter level, Fluid fluid, BlockPos sourcePos, BlockState sourceState, Direction direction,
			BlockPos testPos, BlockState testState, FluidState testFluidState, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_FLUIDS)) return original.call(self, level, fluid, sourcePos, sourceState, direction, testPos, testState, testFluidState);
		FluidSpread.Memo memo = FluidSpread.current();
		int key = memo == null ? -1 : memo.passKey(sourcePos, direction);
		if (key == -1) return original.call(self, level, fluid, sourcePos, sourceState, direction, testPos, testState, testFluidState);
		byte known = memo.pass(key);
		if (known != -1) return known == 1;
		boolean passes = original.call(self, level, fluid, sourcePos, sourceState, direction, testPos, testState, testFluidState);
		memo.pass(key, passes);
		return passes;
	}
}

package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.FluidWalls;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FlowingFluid.class)
public abstract class FluidWallMixin {
	@WrapMethod(method = "canPassThroughWall")
	private static boolean afterburner$rememberedWall(Direction direction, BlockGetter level, BlockPos sourcePos, BlockState sourceState,
			BlockPos targetPos, BlockState targetState, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_FLUIDS) || SharedConstants.DEBUG_DISABLE_LIQUID_SPREADING || SharedConstants.DEBUG_ONLY_GENERATE_HALF_THE_WORLD
				|| sourceState.getBlock().hasDynamicShape() || targetState.getBlock().hasDynamicShape()) {
			return original.call(direction, level, sourcePos, sourceState, targetPos, targetState);
		}
		FluidWalls.Table table = FluidWalls.table();
		int known = table.find(sourceState, targetState, direction);
		if (known != -1) {
			if (FluidWalls.CHECK) FluidWalls.check(known == 1, original.call(direction, level, sourcePos, sourceState, targetPos, targetState));
			return known == 1;
		}
		boolean passes = original.call(direction, level, sourcePos, sourceState, targetPos, targetState);
		table.remember(sourceState, targetState, direction, passes);
		return passes;
	}
}

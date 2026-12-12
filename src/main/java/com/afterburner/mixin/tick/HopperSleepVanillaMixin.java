package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = HopperBlockEntity.class, priority = 1500)
public abstract class HopperSleepVanillaMixin {
	@WrapMethod(method = "getAttachedContainer")
	private static @Nullable Container afterburner$sawFront(Level level, BlockPos pos, HopperBlockEntity hopper, Operation<Container> original) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, pos, hopper);
		return SleepingHoppers.saw(hopper, false, original.call(level, pos, hopper));
	}

	@WrapMethod(method = "getSourceContainer")
	private static @Nullable Container afterburner$sawAbove(Level level, Hopper hopper, BlockPos pos, BlockState state, Operation<Container> original) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, hopper, pos, state);
		return SleepingHoppers.saw(hopper, true, original.call(level, hopper, pos, state));
	}
}

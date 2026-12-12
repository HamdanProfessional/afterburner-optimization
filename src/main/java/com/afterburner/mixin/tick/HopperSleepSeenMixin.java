package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HopperBlockEntity.class)
public abstract class HopperSleepSeenMixin {
	@WrapOperation(method = "ejectItems", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;getAttachedContainer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Lnet/minecraft/world/Container;"))
	private static Container afterburner$sawFront(Level level, BlockPos pos, HopperBlockEntity hopper, Operation<Container> original) {
		Container found = original.call(level, pos, hopper);
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return found;
		BlockState state = hopper.getBlockState();
		if (state.hasProperty(HopperBlock.FACING)) {
			Direction facing = state.getValue(HopperBlock.FACING);
			SleepingHoppers.saw(hopper, false, level, pos.relative(facing), found);
		}
		return found;
	}

	@WrapOperation(method = "suckInItems", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;getSourceContainer(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/Container;"))
	private static Container afterburner$sawAbove(Level level, Hopper hopper, BlockPos pos, BlockState state, Operation<Container> original) {
		Container found = original.call(level, hopper, pos, state);
		if (!MixinFailures.failed(Features.IDLE_HOPPERS)) SleepingHoppers.saw(hopper, true, level, pos, found);
		return found;
	}
}

package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(HopperBlockEntity.class)
public abstract class HopperSleepSawMixin {
	@Shadow
	private Direction facing;

	@WrapMethod(method = "getAttachedContainer")
	private static @Nullable Container afterburner$sawFront(Level level, BlockPos pos, HopperBlockEntity self, Operation<Container> original) {
		Container container = original.call(level, pos, self);
		if (container != null && !MixinFailures.failed(Features.IDLE_HOPPERS)) {
			SleepingHoppers.saw(self, false, afterburner$blockEntity(level, pos.relative(((HopperSleepSawMixin) (Object) self).facing), container));
		}
		return container;
	}

	@WrapMethod(method = "getSourceContainer")
	private static @Nullable Container afterburner$sawAbove(Level level, Hopper hopper, BlockPos pos, BlockState state, Operation<Container> original) {
		Container container = original.call(level, hopper, pos, state);
		if (container != null && !MixinFailures.failed(Features.IDLE_HOPPERS)) {
			SleepingHoppers.saw(hopper, true, afterburner$blockEntity(level, pos, container));
		}
		return container;
	}

	@Unique
	private static @Nullable BlockEntity afterburner$blockEntity(Level level, BlockPos pos, Container container) {
		if (container instanceof BlockEntity entity) return entity;
		if (container instanceof CompoundContainer) return level.getBlockEntity(pos);
		return null;
	}
}

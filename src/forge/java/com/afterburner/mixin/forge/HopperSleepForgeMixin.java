package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

@Mixin(value = VanillaInventoryCodeHooks.class, priority = 900)
public abstract class HopperSleepForgeMixin {
	@WrapOperation(method = "insertHook", at = @At(value = "INVOKE",
			target = "Lnet/neoforged/neoforge/items/VanillaInventoryCodeHooks;getAttachedItemHandler(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Ljava/util/Optional;"))
	private static Optional<Pair<IItemHandler, Object>> afterburner$sawFront(Level level, BlockPos pos, Direction facing,
			Operation<Optional<Pair<IItemHandler, Object>>> original, @Local(argsOnly = true) HopperBlockEntity hopper) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, pos, facing);
		return SleepingHoppers.saw(hopper, false, original.call(level, pos, facing));
	}

	@WrapOperation(method = "extractHook", at = @At(value = "INVOKE",
			target = "Lnet/neoforged/neoforge/items/VanillaInventoryCodeHooks;getSourceItemHandler(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;)Ljava/util/Optional;"))
	private static Optional<Pair<IItemHandler, Object>> afterburner$sawAbove(Level level, Hopper hopper,
			Operation<Optional<Pair<IItemHandler, Object>>> original) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, hopper);
		return SleepingHoppers.saw(hopper, true, original.call(level, hopper));
	}
}

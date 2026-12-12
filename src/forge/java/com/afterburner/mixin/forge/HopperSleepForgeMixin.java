package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

@Mixin(VanillaInventoryCodeHooks.class)
public abstract class HopperSleepForgeMixin {
	@WrapOperation(method = "insertHook", at = @At(value = "INVOKE",
			target = "Lnet/minecraftforge/items/VanillaInventoryCodeHooks;getItemHandler(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;Lnet/minecraft/core/Direction;)Ljava/util/Optional;"))
	private static Optional<Pair<IItemHandler, Object>> afterburner$sawFront(Level level, Hopper hopper, Direction facing,
			Operation<Optional<Pair<IItemHandler, Object>>> original) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, hopper, facing);
		return SleepingHoppers.saw(hopper, false, original.call(level, hopper, facing));
	}

	@WrapOperation(method = "extractHook", at = @At(value = "INVOKE",
			target = "Lnet/minecraftforge/items/VanillaInventoryCodeHooks;getItemHandler(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;Lnet/minecraft/core/Direction;)Ljava/util/Optional;"))
	private static Optional<Pair<IItemHandler, Object>> afterburner$sawAbove(Level level, Hopper hopper, Direction facing,
			Operation<Optional<Pair<IItemHandler, Object>>> original) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, hopper, facing);
		return SleepingHoppers.saw(hopper, true, original.call(level, hopper, facing));
	}
}

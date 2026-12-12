package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class HopperWatchFurnaceMixin {
	@WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
	private static void afterburner$changed(Level level, BlockPos pos, BlockState state, Operation<Void> original,
			@Local(argsOnly = true) AbstractFurnaceBlockEntity entity) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) { original.call(level, pos, state); return; }
		SleepingHoppers.changed(entity);
		original.call(level, pos, state);
	}

	@Inject(method = "setItem", at = @At("HEAD"))
	private void afterburner$itemSet(int slot, ItemStack stack, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return;
		SleepingHoppers.itemsChanged((BlockEntity) (Object) this);
	}
}

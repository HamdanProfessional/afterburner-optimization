package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperFull;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
public abstract class ForgeHopperEjectMixin {
	@WrapOperation(method = "ejectItems", at = @At(value = "INVOKE",
			target = "Lnet/neoforged/neoforge/items/VanillaInventoryCodeHooks;insertHook(Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Z"))
	private static boolean afterburner$stopAtFull(HopperBlockEntity self, Operation<Boolean> original, @Cancellable CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FORGE_HOPPERS)) return original.call(self);
		HopperFull.facesFull = false;
		boolean moved = original.call(self);
		if (!moved && HopperFull.facesFull) cir.setReturnValue(false);
		return moved;
	}
}

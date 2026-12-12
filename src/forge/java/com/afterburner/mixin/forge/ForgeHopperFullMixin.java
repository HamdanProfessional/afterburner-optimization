package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.FullTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.VanillaHopperItemHandler;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VanillaInventoryCodeHooks.class)
public abstract class ForgeHopperFullMixin {
	@Inject(method = "isFull", at = @At("HEAD"), cancellable = true)
	private static void afterburner$full(IItemHandler handler, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.FORGE_HOPPERS)) return;
		if (!afterburner$vanilla(handler)) return;
		for (int slot = 0; slot < handler.getSlots(); slot++) {
			ItemStack stack = handler.getStackInSlot(slot);
			if (stack.isEmpty() || stack.getCount() < Math.min(stack.getMaxStackSize(), handler.getSlotLimit(slot))) {
				cir.setReturnValue(false);
				return;
			}
		}
		cir.setReturnValue(true);
	}

	@WrapOperation(method = "insertHook", at = @At(value = "INVOKE",
			target = "Lnet/minecraftforge/items/VanillaInventoryCodeHooks;isFull(Lnet/minecraftforge/items/IItemHandler;)Z"))
	private static boolean afterburner$tellHopper(IItemHandler handler, Operation<Boolean> original, @Local(argsOnly = true) HopperBlockEntity hopper) {
		if (MixinFailures.failed(Features.FORGE_HOPPERS)) return original.call(handler);
		boolean full = original.call(handler);
		if (full && afterburner$vanilla(handler)) ((FullTarget) hopper).afterburner$facesFull(true);
		return full;
	}

	@Unique
	private static boolean afterburner$vanilla(IItemHandler handler) {
		Class<?> type = handler.getClass();
		return type == InvWrapper.class || type == SidedInvWrapper.class || type == VanillaHopperItemHandler.class;
	}
}

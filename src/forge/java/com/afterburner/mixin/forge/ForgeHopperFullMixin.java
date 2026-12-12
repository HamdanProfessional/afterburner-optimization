package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HopperFull;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.VanillaHopperItemHandler;
import net.neoforged.neoforge.items.VanillaInventoryCodeHooks;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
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
		boolean full = true;
		for (int slot = 0; slot < handler.getSlots(); slot++) {
			ItemStack stack = handler.getStackInSlot(slot);
			if (stack.isEmpty() || stack.getCount() < Math.min(stack.getMaxStackSize(), handler.getSlotLimit(slot))) {
				full = false;
				break;
			}
		}
		HopperFull.facesFull = full;
		cir.setReturnValue(full);
	}

	@Unique
	private static boolean afterburner$vanilla(IItemHandler handler) {
		Class<?> type = handler.getClass();
		return type == InvWrapper.class || type == SidedInvWrapper.class || type == VanillaHopperItemHandler.class;
	}
}

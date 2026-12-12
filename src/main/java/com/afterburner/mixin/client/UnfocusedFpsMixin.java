package com.afterburner.mixin.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class UnfocusedFpsMixin {
	@Unique
	private static final int afterburner$LIMIT = 30;

	@Inject(method = "getLimitFramerate", at = @At("RETURN"), cancellable = true)
	private void afterburner$unfocused(CallbackInfoReturnable<Integer> cir) {
		if (cir.getReturnValue() > afterburner$LIMIT && !Display.isActive()) cir.setReturnValue(afterburner$LIMIT);
	}
}

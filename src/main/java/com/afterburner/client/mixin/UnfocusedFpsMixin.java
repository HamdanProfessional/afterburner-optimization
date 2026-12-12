package com.afterburner.client.mixin;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class UnfocusedFpsMixin {
	@Unique
	private static final int afterburner$LIMIT = 30;
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
	private void afterburner$unfocused(CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.UNFOCUSED_FPS) || cir.getReturnValueI() <= afterburner$LIMIT) return;
		Window window = this.minecraft.getWindow();
		if (!window.isFocused()) cir.setReturnValue(afterburner$LIMIT);
	}
}

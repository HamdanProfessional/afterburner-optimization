package com.afterburner.client.mixin.compat;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.vector.fabric.terrain.AnimatedSpriteTracker")
public class VectorsAnimationMixin {
	@Inject(method = "isFallbackActive", at = @At("HEAD"), cancellable = true, require = 0)
	private static void afterburner$keepAnimating(CallbackInfoReturnable<Boolean> cir) {
		if (Features.CHUNK_BATCHING.enabled() && !MixinFailures.failed(Features.CHUNK_BATCHING)) cir.setReturnValue(true);
	}
}

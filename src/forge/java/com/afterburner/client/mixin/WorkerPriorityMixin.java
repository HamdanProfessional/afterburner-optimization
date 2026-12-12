package com.afterburner.client.mixin;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.util.Util$2")
public class WorkerPriorityMixin {
	@Inject(method = "onStart", at = @At("HEAD"))
	private void afterburner$lowerPriority(CallbackInfo ci) {
		if (MixinFailures.failed(Features.WORKER_PRIORITY)) return;
		Thread.currentThread().setPriority(Thread.NORM_PRIORITY - 1);
	}
}

package com.afterburner.client.mixin.perf;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.WrapWithCondition;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.client.FramerateLimiter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FramerateLimiter.class)
public class CapWaitMixin {
	private static boolean afterburner$relaxed;

	@Inject(method = "limitDisplayFPS", at = @At("HEAD"))
	private static void afterburner$checkCap(int framerateLimit, CallbackInfo ci) {
		if (MixinFailures.failed(Features.LOADING_SCREEN_CAP)) {
			afterburner$relaxed = false;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		afterburner$relaxed = mc != null && mc.options != null && framerateLimit < mc.options.framerateLimit().get();
	}

	@WrapWithCondition(method = "limitDisplayFPS", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;onSpinWait()V"))
	private static boolean afterburner$parkInstead() {
		if (!afterburner$relaxed) return true;
		LockSupport.parkNanos(100_000L);
		return false;
	}
}

package com.afterburner.bench.mixin.client;

import com.afterburner.bench.client.AutoBench;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class BenchKeyboardMixin {
	@Inject(method = {"keyPress", "charTyped"}, at = @At("HEAD"), cancellable = true)
	private void afterburner$ignoreDuringBenchmark(CallbackInfo ci) {
		if (AutoBench.ignoresInput(true)) ci.cancel();
	}
}

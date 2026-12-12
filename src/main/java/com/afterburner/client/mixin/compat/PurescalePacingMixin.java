package com.afterburner.client.mixin.compat;

import com.afterburner.client.perf.FpsTarget;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "com.purescale.client.render.PurescaleRenderer")
public class PurescalePacingMixin {
	@WrapMethod(method = "baseFpsLimitTick", require = 0)
	private static void afterburner$baseCap(Operation<Void> original) {
		timed(original);
	}

	@WrapMethod(method = "framePaceTick", require = 0)
	private static void afterburner$pace(Operation<Void> original) {
		timed(original);
	}

	@WrapMethod(method = "paceGeneratedFrame", require = 0)
	private static void afterburner$paceGenerated(int factor, long now, Operation<Void> original) {
		if (!FpsTarget.timing()) {
			original.call(factor, now);
			return;
		}
		long start = System.nanoTime();
		original.call(factor, now);
		FpsTarget.idle(System.nanoTime() - start);
	}

	private static void timed(Operation<Void> original) {
		if (!FpsTarget.timing()) {
			original.call();
			return;
		}
		long start = System.nanoTime();
		original.call();
		FpsTarget.idle(System.nanoTime() - start);
	}
}

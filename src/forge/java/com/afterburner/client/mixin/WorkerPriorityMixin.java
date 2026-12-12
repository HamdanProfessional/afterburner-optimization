package com.afterburner.client.mixin;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.ForkJoinWorkerThread;

@Mixin(Util.class)
public class WorkerPriorityMixin {
	@ModifyReturnValue(method = "lambda$makeExecutor$3", at = @At("RETURN"))
	private static ForkJoinWorkerThread afterburner$lowerPriority(ForkJoinWorkerThread thread) {
		if (MixinFailures.failed(Features.WORKER_PRIORITY)) return thread;
		thread.setPriority(Thread.NORM_PRIORITY - 1);
		return thread;
	}
}

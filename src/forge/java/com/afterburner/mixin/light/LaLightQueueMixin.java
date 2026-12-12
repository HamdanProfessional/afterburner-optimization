package com.afterburner.mixin.light;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.light.LaStats;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ThreadedLevelLightEngine.class)
public abstract class LaLightQueueMixin {
	@Shadow
	@Final
	private ObjectList<?> lightTasks;

	@Unique
	private int afterburner$removed;

	@WrapMethod(method = "runUpdate")
	private void afterburner$runUpdate(Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_LIGHT_QUEUE)) {
			original.call();
			return;
		}
		afterburner$removed = 0;
		try {
			original.call();
		} finally {
			int done = afterburner$removed;
			afterburner$removed = 0;
			lightTasks.removeElements(0, done);
			LaStats.QUEUE_BATCHES.incrementAndGet();
			LaStats.QUEUE_TASKS.addAndGet(done);
		}
	}

	@WrapOperation(method = "runUpdate", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectListIterator;remove()V"))
	private void afterburner$skipRemove(ObjectListIterator<?> iterator, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_LIGHT_QUEUE)) {
			original.call(iterator);
		} else {
			afterburner$removed++;
		}
	}
}

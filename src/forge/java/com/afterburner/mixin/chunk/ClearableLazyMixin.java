package com.afterburner.mixin.chunk;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraftforge.common.util.ClearableLazy$Concurrent")
public abstract class ClearableLazyMixin {
	@WrapMethod(method = "get")
	private Object afterburner$askAgain(Operation<Object> original) {
		if (MixinFailures.failed(Features.PARALLEL_WORLDGEN)) return original.call();
		Object value = original.call();
		return value != null ? value : original.call();
	}
}

package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.PoolStats;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferPool;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(DensityBufferPool.class)
public abstract class DensityPoolStatsMixin {
	@Shadow
	@Final
	private List<ScopedDensityBuffer> buffers;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void afterburner$made(int maxAge, CallbackInfo ci) {
		if (PoolStats.ON) PoolStats.created();
	}

	@WrapMethod(method = "acquire")
	private ScopedDensityBuffer afterburner$count(int size, Operation<ScopedDensityBuffer> original) {
		if (!PoolStats.ON) return original.call(size);
		int before = buffers.size();
		ScopedDensityBuffer buffer = original.call(size);
		PoolStats.acquired(Mth.roundToward(size, 16), buffers.size() < before, before);
		return buffer;
	}

	@WrapMethod(method = "garbageCollect")
	private void afterburner$countCleanup(Operation<Void> original) {
		if (!PoolStats.ON) {
			original.call();
			return;
		}
		int before = buffers.size();
		original.call();
		PoolStats.evicted(before - buffers.size());
	}
}

package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.DensityCellPool;
import com.afterburner.worldgen.DensityCells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferArena;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(SamplerContext.class)
public abstract class SamplerCellsMixin implements DensityCells {
	@Unique
	private List<ScopedDensityBuffer> afterburner$held;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void afterburner$track(ContextMap userFields, DensityBufferArena arena, boolean enableCaches, CallbackInfo ci) {
		if (enableCaches && arena instanceof DensityCellPool pool && !MixinFailures.failed(Features.REUSED_DENSITY_BUFFERS)) pool.afterburner$track(this);
	}

	@WrapOperation(method = "sampleVolumeCached", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/densityfunction/SamplerContext;acquireBuffer(Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;)Lnet/minecraft/world/level/levelgen/densityfunction/ScopedDensityBuffer;"))
	private ScopedDensityBuffer afterburner$held(SamplerContext context, DensityVolume volume, Operation<ScopedDensityBuffer> original) {
		ScopedDensityBuffer buffer = original.call(context, volume);
		if (afterburner$held == null) afterburner$held = new ArrayList<>(16);
		afterburner$held.add(buffer);
		return buffer;
	}

	@WrapOperation(method = "sampleVolumeCached", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/densityfunction/ScopedDensityBuffer;close()V"))
	private void afterburner$letGo(ScopedDensityBuffer buffer, Operation<Void> original) {
		if (afterburner$held != null) afterburner$held.remove(buffer);
		original.call(buffer);
	}

	@Override
	public void afterburner$reclaim() {
		List<ScopedDensityBuffer> held = afterburner$held;
		if (held == null) return;
		afterburner$held = null;
		for (int i = 0, n = held.size(); i < n; i++) held.get(i).close();
	}
}

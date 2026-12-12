package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.DensityCellPool;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferPool;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RandomState.class)
public abstract class DensityReleaseMixin {
	@WrapMethod(method = "releaseDensityBufferPool")
	private void afterburner$reclaim(DensityBufferPool pool, Operation<Void> original) {
		if (pool instanceof DensityCellPool cells && !MixinFailures.failed(Features.REUSED_DENSITY_BUFFERS)) cells.afterburner$reclaimAll();
		original.call(pool);
	}
}

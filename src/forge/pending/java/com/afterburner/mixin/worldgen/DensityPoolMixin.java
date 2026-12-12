package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.DensityCellPool;
import com.afterburner.worldgen.DensityCells;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.ArrayList;
import java.util.List;

@Mixin(DensityBufferPool.class)
public abstract class DensityPoolMixin implements DensityCellPool {
	@Unique
	private final List<DensityCells> afterburner$contexts = new ArrayList<>(2);

	@Override
	public void afterburner$track(DensityCells context) {
		afterburner$contexts.add(context);
	}

	@Override
	public void afterburner$reclaimAll() {
		for (int i = 0, n = afterburner$contexts.size(); i < n; i++) afterburner$contexts.get(i).afterburner$reclaim();
		afterburner$contexts.clear();
	}
}

package com.afterburner.worldgen;

public interface DensityCellPool {
	void afterburner$track(DensityCells context);

	void afterburner$reclaimAll();
}

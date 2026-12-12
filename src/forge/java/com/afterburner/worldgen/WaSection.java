package com.afterburner.worldgen;

import net.minecraft.world.level.block.state.BlockState;

public interface WaSection {
	void afterburner$setRun(int x, int yTop, int z, int n, BlockState state);

	int[] afterburner$counts();
}

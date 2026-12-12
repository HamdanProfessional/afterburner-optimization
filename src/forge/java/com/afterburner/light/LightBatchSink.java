package com.afterburner.light;

import net.minecraft.world.level.LightLayer;

public interface LightBatchSink {
	void afterburner$lightChanged(LightLayer layer, long[] sections);
}

package com.afterburner.client.texture;

import it.unimi.dsi.fastutil.ints.IntList;

public interface AtlasFrames {
	int afterburner$frameIndex();

	IntList afterburner$uniqueFrames();

	int afterburner$rowSize();

	boolean afterburner$interpolates();

	void afterburner$releaseFrames();
}

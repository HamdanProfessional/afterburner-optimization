package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

public interface RegionList {
	void afterburner$append(SectionRenderDispatcher.RenderSection section);

	int afterburner$count();

	SectionRenderDispatcher.RenderSection[] afterburner$sections();

	long[] afterburner$keys();

	int[] afterburner$origins();

	void afterburner$refresh();
}

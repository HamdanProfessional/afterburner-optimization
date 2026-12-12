package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jspecify.annotations.Nullable;

public interface RegionMesh {
	long NO_REGION = Long.MIN_VALUE;

	boolean afterburner$inRegion();

	int afterburner$regionSlot();

	long afterburner$regionKey();

	int afterburner$format(ChunkSectionLayer layer);

	void afterburner$setFormat(ChunkSectionLayer layer, int format);

	SectionRenderDispatcher.@Nullable RenderSectionBufferSlice afterburner$slice(SectionRenderDispatcher dispatcher, ChunkSectionLayer layer);

	void afterburner$forgetSlices();

	@Nullable BuiltSection afterburner$owner();

	void afterburner$setOwner(BuiltSection section);
}

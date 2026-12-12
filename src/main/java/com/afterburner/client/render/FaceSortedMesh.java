package com.afterburner.client.render;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import org.jspecify.annotations.Nullable;

public interface FaceSortedMesh {
	@Nullable SectionFaces afterburner$faces(ChunkSectionLayer layer);
}

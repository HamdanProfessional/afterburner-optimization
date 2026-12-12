package com.afterburner.client.render;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

public record BuildStamp(AtomicBoolean cancelled, long section, MeshData.@Nullable SortState sortState, VertexFormat.IndexType indexType, long split) {
	public int frontIndices() {
		return split < 0 ? 0 : (int) (split >>> 32);
	}

	public int pointOfView() {
		return split < 0 ? TranslucentCulling.NO_PARTITION : (int) split;
	}
}

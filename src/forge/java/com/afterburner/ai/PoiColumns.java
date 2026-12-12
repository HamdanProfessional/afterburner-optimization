package com.afterburner.ai;

import org.jspecify.annotations.Nullable;

import java.util.Optional;

public interface PoiColumns {
	Optional<?> afterburner$getOrLoad(long sectionKey);

	Optional<?> @Nullable [] afterburner$column(long chunkKey);

	int afterburner$minSection();

	int afterburner$sectionCount();
}

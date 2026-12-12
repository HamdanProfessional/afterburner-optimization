package com.afterburner.light;

import net.minecraft.world.level.chunk.DataLayer;
import org.jspecify.annotations.Nullable;

public interface LightStorageAccess {
	@Nullable DataLayer afterburner$layer(long sectionNode);

	void afterburner$set(long blockNode, int level);
}

package com.afterburner.mixin.ai;

import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PathNavigationRegion.class)
public interface PathRegionAccessor {
	@Accessor("chunks")
	ChunkAccess[][] afterburner$chunks();

	@Accessor("centerX")
	int afterburner$centerX();

	@Accessor("centerZ")
	int afterburner$centerZ();
}

package com.afterburner.mixin.client;

import com.afterburner.client.BuildCache;
import net.minecraft.world.ChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkCache.class)
public abstract class BuildCacheViewMixin implements BuildCache.Holder {
	@Unique
	private BuildCache ab$buildCache;

	@Override
	public BuildCache ab$buildCache() {
		return ab$buildCache;
	}

	@Override
	public void ab$setBuildCache(BuildCache cache) {
		ab$buildCache = cache;
	}
}

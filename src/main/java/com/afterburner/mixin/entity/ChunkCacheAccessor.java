package com.afterburner.mixin.entity;

import net.minecraft.world.ChunkCache;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkCache.class)
public interface ChunkCacheAccessor {
	@Accessor("chunkX")
	int ab$chunkX();

	@Accessor("chunkZ")
	int ab$chunkZ();

	@Accessor("chunkArray")
	Chunk[][] ab$chunks();
}

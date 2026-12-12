package com.afterburner.mixin.network;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
	@Invoker("getVisibleChunkIfPresent")
	@Nullable ChunkHolder afterburner$visibleChunk(long key);
}

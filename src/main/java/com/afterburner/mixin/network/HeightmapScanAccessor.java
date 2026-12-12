package com.afterburner.mixin.network;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.stream.Stream;

@Mixin(ChunkMap.class)
public interface HeightmapScanAccessor {
	@Invoker("allChunksWithAtLeastStatus")
	Stream<ChunkHolder> afterburner$all(ChunkStatus status);
}

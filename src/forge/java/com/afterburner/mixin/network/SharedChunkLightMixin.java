package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkPackets;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
public abstract class SharedChunkLightMixin {
	@Shadow
	@Final
	public ChunkMap chunkMap;
	@Shadow
	@Final
	private ThreadedLevelLightEngine lightEngine;

	@Inject(method = "onLightUpdate", at = @At("HEAD"))
	private void afterburner$lightChanged(LightLayer layer, SectionPos pos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_PACKETS)) return;
		ChunkPackets.Shared chunk = ChunkPackets.chunkOf(((ChunkMapAccessor) chunkMap).afterburner$visibleChunk(pos.chunk().toLong()));
		if (chunk != null) {
			chunk.afterburner$changed();
			((ChunkPackets.LightChanges) lightEngine).afterburner$lightChanged().add(chunk);
		}
	}
}

package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkPackets;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

@Mixin(ThreadedLevelLightEngine.class)
public abstract class SharedChunkLightBatchMixin implements ChunkPackets.LightChanges {
	@Unique
	private final Queue<ChunkPackets.Shared> afterburner$lightChanged = new ConcurrentLinkedQueue<>();

	@Override
	public Queue<ChunkPackets.Shared> afterburner$lightChanged() {
		return afterburner$lightChanged;
	}

	@Inject(method = "runUpdate", at = @At("TAIL"))
	private void afterburner$batchShown(CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_PACKETS)) return;
		ChunkPackets.Shared chunk;
		while ((chunk = afterburner$lightChanged.poll()) != null) chunk.afterburner$changed();
	}
}

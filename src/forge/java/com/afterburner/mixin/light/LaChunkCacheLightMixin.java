package com.afterburner.mixin.light;

import com.afterburner.light.LaStats;
import com.afterburner.light.LightBatchSink;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import java.util.Arrays;
import java.util.Set;

@Mixin(ServerChunkCache.class)
public abstract class LaChunkCacheLightMixin implements LightBatchSink {
	@Shadow
	@Final
	private Set<ChunkHolder> chunkHoldersToBroadcast;

	@Unique
	private long @Nullable [] afterburner$batch;
	@Unique
	private @Nullable LightLayer afterburner$batchLayer;

	@Shadow
	private @Nullable ChunkHolder getVisibleChunkIfPresent(long key) {
		throw new AssertionError();
	}

	@Shadow
	public abstract void onLightUpdate(LightLayer layer, SectionPos pos);

	@Override
	public void afterburner$lightChanged(LightLayer layer, long[] sections) {
		Arrays.sort(sections);
		afterburner$batch = sections;
		afterburner$batchLayer = layer;
		try {
			onLightUpdate(layer, SectionPos.of(sections[0]));
		} finally {
			afterburner$batch = null;
			afterburner$batchLayer = null;
		}
	}

	@WrapOperation(method = "onLightUpdate", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;execute(Ljava/lang/Runnable;)V"))
	private void afterburner$post(@Coerce BlockableEventLoop<Runnable> loop, Runnable task, Operation<Void> original) {
		long[] sections = afterburner$batch;
		if (sections == null) {
			original.call(loop, task);
			return;
		}
		LightLayer layer = afterburner$batchLayer;
		original.call(loop, (Runnable) () -> afterburner$apply(layer, sections));
	}

	@Unique
	private void afterburner$apply(LightLayer layer, long[] sections) {
		long lastKey = ChunkPos.INVALID_CHUNK_POS;
		ChunkHolder holder = null;
		int lookups = 0;
		for (long section : sections) {
			long key = ChunkPos.asLong(SectionPos.x(section), SectionPos.z(section));
			if (key != lastKey) {
				holder = getVisibleChunkIfPresent(key);
				lastKey = key;
				lookups++;
			}
			if (holder != null && holder.sectionLightChanged(layer, SectionPos.y(section))) {
				chunkHoldersToBroadcast.add(holder);
			}
		}
		LaStats.FANOUT_ROUNDS.incrementAndGet();
		LaStats.FANOUT_SECTIONS.addAndGet(sections.length);
		LaStats.FANOUT_CHUNKS.addAndGet(lookups);
	}
}

package com.afterburner.mixin.client;

import com.afterburner.DevCounters;
import com.afterburner.client.BuildCache;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderChunk.class)
public abstract class BuildCacheScopeMixin {
	@Shadow
	private ChunkCache worldView;
	@Shadow
	@Final
	private BlockPos.MutableBlockPos position;
	@Unique
	private long ab$started;

	@Inject(method = "rebuildChunk", at = @At("HEAD"))
	private void ab$begin(float x, float y, float z, ChunkCompileTaskGenerator generator, CallbackInfo ci) {
		if (DevCounters.ON) ab$started = System.nanoTime();
		BuildCache.begin(worldView, position);
	}

	@Inject(method = "rebuildChunk", at = @At("RETURN"))
	private void ab$end(float x, float y, float z, ChunkCompileTaskGenerator generator, CallbackInfo ci) {
		BuildCache.end(worldView);
		if (DevCounters.ON) {
			DevCounters.BUILDS.increment();
			DevCounters.BUILD_NANOS.add(System.nanoTime() - ab$started);
		}
	}
}

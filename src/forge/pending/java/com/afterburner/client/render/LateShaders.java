package com.afterburner.client.render;

import com.afterburner.Afterburner;
import com.afterburner.client.mixin.memory.PipelineCacheAccessor;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class LateShaders {
	private static final long BUDGET = 3_000_000L;

	private static volatile List<RenderPipeline> transparency = List.of();
	private static boolean lastOn;
	private static boolean seen;
	private static @Nullable PipelineCache building;
	private static final ArrayDeque<Job> jobs = new ArrayDeque<>();

	private record Job(RenderPipeline pipeline, CompletableFuture<CompiledRenderPipeline.Pending> pending) {
	}

	private LateShaders() {
	}

	public static void leftOut(List<RenderPipeline> pipelines) {
		transparency = List.copyOf(pipelines);
	}

	public static void frame(Minecraft mc, @Nullable PipelineCache cache) {
		if (mc.options == null) return;
		boolean on = mc.options.improvedTransparency().get();
		if (on && seen && !lastOn && cache != null) start(cache);
		lastOn = on;
		seen = true;
		if (jobs.isEmpty()) return;
		if (cache != building || !on) {
			stop();
			return;
		}
		Map<RenderPipeline, CompiledRenderPipeline> built = ((PipelineCacheAccessor) cache).afterburner$cache();
		long end = System.nanoTime() + BUDGET;
		while (!jobs.isEmpty() && System.nanoTime() < end) {
			Job job = jobs.peek();
			if (!job.pending().isDone()) break;
			jobs.poll();
			if (job.pending().isCompletedExceptionally() || built.containsKey(job.pipeline())) continue;
			CompiledRenderPipeline.Pending pending = job.pending().getNow(null);
			if (pending == null) continue;
			CompiledRenderPipeline compiled = pending.finishCompile();
			if (compiled != null) cache.insert(job.pipeline(), compiled);
		}
	}

	private static void start(PipelineCache cache) {
		stop();
		Map<RenderPipeline, CompiledRenderPipeline> built = ((PipelineCacheAccessor) cache).afterburner$cache();
		List<RenderPipeline> todo = new ArrayList<>();
		for (RenderPipeline pipeline : transparency) {
			if (!built.containsKey(pipeline)) todo.add(pipeline);
		}
		if (todo.isEmpty()) return;
		building = cache;
		var source = ((PipelineCacheAccessor) cache).afterburner$shaderSource();
		for (RenderPipeline pipeline : todo) {
			CompletableFuture<CompiledRenderPipeline.Pending> pending;
			try {
				pending = RenderSystem.getDevice().compilePipeline(pipeline, source, Util.backgroundExecutor());
			} catch (RuntimeException e) {
				continue;
			}
			jobs.add(new Job(pipeline, pending));
		}
		Afterburner.LOGGER.info("Shaders: building {} for improved transparency over the next frames", jobs.size());
	}

	private static void stop() {
		jobs.clear();
		building = null;
	}
}

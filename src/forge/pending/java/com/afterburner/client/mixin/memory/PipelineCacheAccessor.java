package com.afterburner.client.mixin.memory;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(PipelineCache.class)
public interface PipelineCacheAccessor {
	@Accessor("shaderSource")
	ShaderSource afterburner$shaderSource();

	@Accessor("cache")
	Map<RenderPipeline, CompiledRenderPipeline> afterburner$cache();
}

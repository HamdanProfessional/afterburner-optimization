package com.afterburner.client.mixin.memory;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSystem.class)
public interface RenderSystemAccessor {
	@Accessor("currentPipelineCache")
	static @Nullable PipelineCache afterburner$currentPipelineCache() {
		throw new AssertionError();
	}
}

package com.afterburner.client.mixin.render;

import com.mojang.blaze3d.vertex.StagingBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.mojang.blaze3d.vertex.UberGpuBuffer$StagedAllocationEntry")
public interface StagedEntryAccessor {
	@Accessor("buffer")
	StagingBuffer.BufferHandle afterburner$buffer();
}

package com.afterburner.client.mixin.render;

import com.mojang.blaze3d.vertex.UberGpuBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$SectionUberBuffers")
public interface UberBuffersAccessor {
	@Accessor("vertexBuffer")
	UberGpuBuffer<?> afterburner$vertexBuffer();

	@Accessor("indexBuffer")
	UberGpuBuffer<?> afterburner$indexBuffer();
}

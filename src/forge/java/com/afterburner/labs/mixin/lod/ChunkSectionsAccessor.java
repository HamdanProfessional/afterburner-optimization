package com.afterburner.labs.mixin.lod;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkSectionsToRender.class)
public interface ChunkSectionsAccessor {
	@Accessor("terrainTransformUBO")
	GpuBufferSlice afterburner$terrainTransformUBO();
}

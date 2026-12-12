package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.UploadBudget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.mojang.blaze3d.vertex.StagingBuffer;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Mixin(SectionRenderDispatcher.class)
public abstract class UploadBudgetMixin {
	@Shadow
	@Final
	private Map<ChunkSectionLayer, Object> chunkUberBuffers;
	@Shadow
	@Final
	private StagingBuffer stagingBuffer;
	@Shadow
	@Final
	private AtomicReference<Vec3> cameraPosition;

	@WrapMethod(method = "uploadTerrainBuffersToGpu")
	private void afterburner$paced(Operation<Void> original) {
		if (!UploadBudget.inFrame || MixinFailures.failed(Features.UPLOAD_BUDGET)) {
			original.call();
			return;
		}
		List<UberGpuBuffer<?>> buffers = new ArrayList<>();
		for (Object b : chunkUberBuffers.values()) {
			buffers.add(((UberBuffersAccessor) b).afterburner$vertexBuffer());
			buffers.add(((UberBuffersAccessor) b).afterburner$indexBuffer());
		}
		StagingAccessor staging = (StagingAccessor) stagingBuffer;
		int capacity = staging.afterburner$writeBuffer().capacity();
		double fill = capacity == 0 ? 1 : (double) staging.afterburner$nextWriteOffset() / capacity;
		Vec3 camera = cameraPosition.get();
		UploadBudget.run(buffers, stagingBuffer, fill, camera == null ? Vec3.ZERO : camera,
				entry -> ((StagedEntryAccessor) entry).afterburner$buffer().size(), original::call);
	}
}

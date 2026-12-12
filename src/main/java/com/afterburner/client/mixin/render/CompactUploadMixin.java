package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.CompactVertices;
import com.afterburner.client.render.RegionMesh;
import com.afterburner.client.render.TerrainExtras;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$CompileTask")
public class CompactUploadMixin {
	@WrapOperation(method = "doTask", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;addSectionBuffersToUberBuffer(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;Lnet/minecraft/client/renderer/chunk/CompiledSectionMesh;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;)Z"))
	private boolean afterburner$compact(SectionRenderDispatcher.RenderSection section, ChunkSectionLayer layer, CompiledSectionMesh mesh,
			@Nullable ByteBuffer vertices, @Nullable ByteBuffer indices, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return original.call(section, layer, mesh, vertices, indices);
		if (vertices != null && mesh instanceof RegionMesh regional && regional.afterburner$inRegion()) {
			int count = vertices.remaining() / 28;
			int format = regional.afterburner$format(layer);
			int @Nullable [] @Nullable [] runs = ((TerrainExtras.Holder) mesh).afterburner$blockRuns();
			ByteBuffer wide = null;
			if (format == CompactVertices.VANILLA) {
				if (runs != null && CompactVertices.extendedAppliesTo(layer)) {
					if (TerrainExtras.wide()) {
						wide = CompactVertices.convertWide(vertices, count, regional.afterburner$regionSlot(), runs[layer.ordinal()]);
						if (wide != null) format = CompactVertices.WIDE;
					} else if (CompactVertices.convertExtended(vertices, count, regional.afterburner$regionSlot(), runs[layer.ordinal()])) {
						format = CompactVertices.EXTENDED;
					}
				} else if (CompactVertices.appliesTo(layer) && CompactVertices.convert(vertices, count, regional.afterburner$regionSlot())) {
					format = CompactVertices.COMPACT;
				}
				regional.afterburner$setFormat(layer, format);
			}
			if (format == CompactVertices.COMPACT) vertices = vertices.slice(vertices.position(), count * CompactVertices.SIZE);
			if (format == CompactVertices.WIDE) {
				if (wide == null) {
					if (runs != null) wide = CompactVertices.convertWide(vertices, count, regional.afterburner$regionSlot(), runs[layer.ordinal()]);
					if (wide == null) throw new IllegalStateException("A wide section layer lost its block runs before it was uploaded");
				}
				boolean uploaded;
				try {
					uploaded = original.call(section, layer, mesh, wide, indices);
				} finally {
					MemoryUtil.memFree(wide);
				}
				if (uploaded && runs != null) runs[layer.ordinal()] = null;
				return uploaded;
			}
			boolean uploaded = original.call(section, layer, mesh, vertices, indices);
			if (uploaded && runs != null) runs[layer.ordinal()] = null;
			return uploaded;
		}
		return original.call(section, layer, mesh, vertices, indices);
	}
}

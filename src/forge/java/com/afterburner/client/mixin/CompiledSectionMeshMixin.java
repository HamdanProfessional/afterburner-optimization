package com.afterburner.client.mixin;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.FaceSortedMesh;
import com.afterburner.client.render.SectionFaces;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.TranslucencyPointOfView;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(CompiledSectionMesh.class)
public class CompiledSectionMeshMixin implements FaceSortedMesh {
	@Unique
	private final SectionFaces[] afterburner$faces = new SectionFaces[ChunkSectionLayer.values().length];

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterburner$sortFaces(TranslucencyPointOfView pointOfView, SectionCompiler.Results results, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FACE_CULLING)) return;
		TranslucencyPointOfViewAccessor camera = (TranslucencyPointOfViewAccessor) (Object) pointOfView;
		for (Map.Entry<ChunkSectionLayer, MeshData> entry : results.renderedLayers.entrySet()) {
			ChunkSectionLayer layer = entry.getKey();
			MeshData mesh = entry.getValue();
			MeshData.DrawState state = mesh.drawState();
			if (layer.sortOnUpload() || mesh.indexBuffer() != null || state.mode() != VertexFormat.Mode.QUADS
					|| state.format() != DefaultVertexFormat.BLOCK) continue;
			afterburner$faces[layer.ordinal()] = SectionFaces.sort(mesh.vertexBuffer(), state.vertexCount(), state.format().getVertexSize(),
					camera.afterburner$x(), camera.afterburner$y(), camera.afterburner$z(), null);
		}
	}

	@Override
	public @Nullable SectionFaces afterburner$faces(ChunkSectionLayer layer) {
		return afterburner$faces[layer.ordinal()];
	}
}

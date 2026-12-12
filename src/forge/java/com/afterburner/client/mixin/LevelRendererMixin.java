package com.afterburner.client.mixin;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.FaceSortedMesh;
import com.afterburner.client.render.SectionFaces;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderPass;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@WrapOperation(method = "prepareChunkRenders", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private boolean afterburner$drawVisibleFaces(List<Object> list, Object element, Operation<Boolean> original,
			@Local SectionMesh mesh, @Local BlockPos origin, @Local ChunkSectionLayer layer,
			@Local(argsOnly = true, ordinal = 0) double cameraX, @Local(argsOnly = true, ordinal = 1) double cameraY,
			@Local(argsOnly = true, ordinal = 2) double cameraZ) {
		if (MixinFailures.failed(Features.FACE_CULLING)) return original.call(list, element);
		if (element instanceof RenderPass.Draw<?> draw && draw.indexBuffer() == null && draw.firstIndex() == 0 && mesh instanceof FaceSortedMesh sorted) {
			SectionFaces faces = sorted.afterburner$faces(layer);
			if (faces != null && faces.matches(draw.indexCount())) {
				int[] run = faces.visibleRun(cameraX - origin.getX(), cameraY - origin.getY(), cameraZ - origin.getZ());
				if (run == SectionFaces.NONE) return true;
				if (run != null) {
					RenderPass.Draw<?> part = afterburner$part(draw, run);
					return original.call(list, part);
				}
			}
		}
		return original.call(list, element);
	}

	@Unique
	private static <T> RenderPass.Draw<T> afterburner$part(RenderPass.Draw<T> draw, int[] run) {
		return new RenderPass.Draw<>(draw.slot(), draw.vertexBuffer(), draw.indexBuffer(), draw.indexType(), run[0] * 6, (run[1] - run[0]) * 6,
				draw.uniformUploaderConsumer());
	}
}

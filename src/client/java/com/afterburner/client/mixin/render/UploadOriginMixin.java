package com.afterburner.client.mixin.render;

import com.afterburner.client.render.UploadBudget;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class UploadOriginMixin {
	@Shadow
	public abstract BlockPos getRenderOrigin();

	@Inject(method = "addSectionBuffersToUberBuffer", at = @At("HEAD"))
	private void afterburner$origin(ChunkSectionLayer layer, CompiledSectionMesh key, ByteBuffer vertexBuffer, ByteBuffer indexBuffer,
			CallbackInfoReturnable<Boolean> cir) {
		UploadBudget.staged(key, getRenderOrigin());
	}
}

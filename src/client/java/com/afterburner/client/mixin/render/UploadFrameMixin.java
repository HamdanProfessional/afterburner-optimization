package com.afterburner.client.mixin.render;

import com.afterburner.client.render.UploadBudget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class UploadFrameMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;uploadTerrainBuffersToGpu()V"))
	private void afterburner$frameUpload(SectionRenderDispatcher dispatcher, Operation<Void> original) {
		UploadBudget.inFrame = true;
		try {
			original.call(dispatcher);
		} finally {
			UploadBudget.inFrame = false;
		}
	}
}

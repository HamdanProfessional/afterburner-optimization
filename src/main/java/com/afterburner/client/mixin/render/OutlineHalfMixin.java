package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.render.OutlineScale;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public class OutlineHalfMixin {
	@Shadow
	@Final
	private RenderTarget entityOutlineTarget;

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PostChain;addToFrame(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;IILnet/minecraft/client/renderer/PostChain$TargetBundle;)V"), require = 0)
	private void afterburner$halfOutline(PostChain chain, FrameGraphBuilder frame, int width, int height, PostChain.TargetBundle targets, Operation<Void> original) {
		if (!MixinFailures.failed(Features.HALF_OUTLINE) && !Addons.shaderPackActive()) {
			width = OutlineScale.half(width);
			height = OutlineScale.half(height);
		}
		RenderTarget target = this.entityOutlineTarget;
		if (target.width != width || target.height != height) target.resize(width, height);
		original.call(chain, frame, width, height, targets);
	}

	@WrapOperation(method = "blitEntityOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitAndBlendToTexture(Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"), require = 0)
	private void afterburner$smoothBlit(RenderTarget self, com.mojang.renderpearl.api.textures.GpuTextureView output, com.mojang.renderpearl.api.textures.GpuTextureView depth, Operation<Void> original) {
		OutlineScale.blitting = !MixinFailures.failed(Features.HALF_OUTLINE) && !Addons.shaderPackActive();
		try {
			original.call(self, output, depth);
		} finally {
			OutlineScale.blitting = false;
		}
	}
}

package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.render.OutlineScale;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public class OutlineHalfMixin {
	@Shadow
	private RenderTarget entityOutlineTarget;

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PostChain;addToFrame(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;IILnet/minecraft/client/renderer/PostChain$TargetBundle;)V", ordinal = 0), require = 0)
	private void afterburner$halfOutline(PostChain chain, FrameGraphBuilder frame, int width, int height, PostChain.TargetBundle targets, Operation<Void> original) {
		if (!MixinFailures.failed(Features.HALF_OUTLINE) && !Addons.shaderPackActive()) {
			width = OutlineScale.half(width);
			height = OutlineScale.half(height);
		}
		RenderTarget target = this.entityOutlineTarget;
		if (target != null && (target.width != width || target.height != height)) target.resize(width, height);
		original.call(chain, frame, width, height, targets);
	}

	@WrapOperation(method = "doEntityOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitAndBlendToTexture(Lcom/mojang/blaze3d/textures/GpuTextureView;)V"), require = 0)
	private void afterburner$smoothBlit(RenderTarget self, GpuTextureView output, Operation<Void> original) {
		OutlineScale.blitting = !MixinFailures.failed(Features.HALF_OUTLINE) && !Addons.shaderPackActive();
		try {
			original.call(self, output);
		} finally {
			OutlineScale.blitting = false;
		}
	}
}

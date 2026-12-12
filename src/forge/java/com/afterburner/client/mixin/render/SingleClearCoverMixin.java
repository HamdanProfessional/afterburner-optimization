package com.afterburner.client.mixin.render;

import com.afterburner.client.render.SingleClear;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlCommandEncoder.class)
public class SingleClearCoverMixin {
	@Inject(method = "clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V", at = @At("HEAD"))
	private void afterburner$covered(GpuTexture color, int colour, GpuTexture depth, double clearDepth, CallbackInfo ci) {
		SingleClear.covered(color, depth);
	}
}

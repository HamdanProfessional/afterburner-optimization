package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.texture.CompressedAtlas;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.opengl.GlDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;

@Mixin(GlDevice.class)
public class CompressedDeviceMixin {
	@WrapOperation(method = "createTexture(Ljava/lang/String;ILcom/mojang/blaze3d/textures/TextureFormat;IIIIZ)Lcom/mojang/blaze3d/textures/GpuTexture;", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/opengl/GlStateManager;_texImage2D(IIIIIIIILjava/nio/ByteBuffer;)V"))
	private void afterburner$compressedLevel(int target, int level, int internalFormat, int width, int height, int border, int format, int type,
			ByteBuffer pixels, Operation<Void> original) {
		if (MixinFailures.failed(Features.COMPRESSED_ATLAS) || !CompressedAtlas.allocating(target, internalFormat, pixels)) {
			original.call(target, level, internalFormat, width, height, border, format, type, pixels);
			return;
		}
		if (CompressedAtlas.allocate(level, width, height)) return;
		for (int[] done : CompressedAtlas.takeAllocated()) {
			original.call(target, done[0], internalFormat, done[1], done[2], border, format, type, null);
		}
		original.call(target, level, internalFormat, width, height, border, format, type, pixels);
	}
}

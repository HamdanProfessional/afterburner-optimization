package com.afterburner.client.mixin.texture;

import com.afterburner.client.texture.AlphaMask;
import com.afterburner.client.texture.FreeablePixels;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteContents.class)
public class SpriteFreeMixin implements FreeablePixels {
	@Shadow
	NativeImage[] byMipLevel;
	@Shadow
	@Final
	private NativeImage originalImage;
	@Unique
	private boolean afterburner$freed;
	@Unique
	private @Nullable AlphaMask afterburner$mask;

	@Override
	public long afterburner$freePixels() {
		if (afterburner$freed || originalImage.getPointer() == 0L) return 0;
		NativeImage[] mips = byMipLevel;
		for (NativeImage mip : mips) {
			if (mip.getPointer() == 0L) return 0;
		}
		afterburner$mask = afterburner$maskOf(originalImage);
		long bytes = 0;
		for (NativeImage mip : mips) bytes += (long) mip.getWidth() * mip.getHeight() * 4;
		afterburner$freed = true;
		byMipLevel = new NativeImage[0];
		for (NativeImage mip : mips) mip.close();
		originalImage.close();
		return bytes;
	}

	@Override
	public boolean afterburner$freed() {
		return afterburner$freed;
	}

	@Unique
	private static @Nullable AlphaMask afterburner$maskOf(NativeImage image) {
		int width = image.getWidth(), height = image.getHeight();
		boolean any = false;
		for (int y = 0; y < height && !any; y++) {
			for (int x = 0; x < width; x++) {
				if (image.getPixel(x, y) >>> 24 == 0) {
					any = true;
					break;
				}
			}
		}
		return any ? AlphaMask.of(width, height, true, false, (x, y) -> image.getPixel(x, y) >>> 24) : null;
	}

	@WrapOperation(method = "isTransparent", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;getPixel(II)I"))
	private int afterburner$pixel(NativeImage image, int x, int y, Operation<Integer> original) {
		if (!afterburner$freed) return original.call(image, x, y);
		AlphaMask mask = afterburner$mask;
		return mask != null && mask.isClear(x, y) ? 0 : 0xFF000000;
	}

	@Inject(method = "uploadFirstFrame", at = @At("HEAD"))
	private void afterburner$noUpload(GpuTexture texture, int mipLevel, CallbackInfo ci) {
		afterburner$mustHavePixels("upload its pixels");
	}

	@Inject(method = "increaseMipLevel", at = @At("HEAD"))
	private void afterburner$noMips(int mipLevel, CallbackInfo ci) {
		afterburner$mustHavePixels("make mip levels");
	}

	@Inject(method = "createAnimationState", at = @At("HEAD"))
	private void afterburner$noAnimation(GpuBufferSlice uboSlice, int spriteUboSize, CallbackInfoReturnable<SpriteContents.AnimationState> cir) {
		afterburner$mustHavePixels("start an animation");
	}

	@Unique
	private void afterburner$mustHavePixels(String what) {
		if (afterburner$freed) {
			throw new IllegalStateException("Afterburner let go of the pixels of this sprite (" + this + ") after its atlas was built, so it cannot " + what
					+ ". Switch off \"spritePixelsFreed\" in config/afterburner.properties if a mod needs them.");
		}
	}
}

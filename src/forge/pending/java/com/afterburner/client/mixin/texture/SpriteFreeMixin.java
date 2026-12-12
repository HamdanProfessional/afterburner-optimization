package com.afterburner.client.mixin.texture;

import com.afterburner.client.texture.AlphaMask;
import com.afterburner.client.texture.FreeablePixels;
import com.afterburner.client.texture.SpritePixels;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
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
	@Shadow private NativeImage[] byMipLevel;
	@Shadow @Final private NativeImage originalImage;
	@Shadow @Final private Transparency transparency;
	@Shadow @Final private int width;
	@Shadow @Final private int height;

	@Unique private boolean afterburner$freed;
	@Unique private @Nullable AlphaMask afterburner$mask;
	@Unique private int afterburner$average;

	@Override
	public long afterburner$freePixels() {
		if (afterburner$freed || originalImage.isClosed()) return 0;
		NativeImage[] mips = byMipLevel;
		for (NativeImage mip : mips) {
			if (mip.isClosed()) return 0;
		}
		afterburner$average = SpritePixels.average(originalImage, width, height);
		afterburner$mask = transparency.isOpaque() ? null : SpritePixels.maskOf(originalImage, transparency);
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

	@Override
	public int afterburner$average() {
		return afterburner$freed ? afterburner$average : SpritePixels.average(originalImage, width, height);
	}

	@WrapOperation(method = "isTransparent", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;getPixel(II)I"))
	private int afterburner$pixel(NativeImage image, int x, int y, Operation<Integer> original) {
		if (!afterburner$freed) return original.call(image, x, y);
		AlphaMask mask = afterburner$mask;
		return mask != null && mask.isClear(x, y) ? 0 : 0xFF000000;
	}

	@WrapOperation(method = "computeTransparency", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/platform/NativeImage;computeTransparency(IIII)Lcom/mojang/blaze3d/platform/Transparency;"))
	private Transparency afterburner$region(NativeImage image, int x0, int y0, int x1, int y1, Operation<Transparency> original) {
		if (!afterburner$freed) return original.call(image, x0, y0, x1, y1);
		AlphaMask mask = afterburner$mask;
		int holds = mask == null ? afterburner$checkBox(x0, y0, x1, y1) : mask.holds(x0, y0, x1, y1);
		return Transparency.of((holds & AlphaMask.CLEAR) != 0, (holds & AlphaMask.SOFT) != 0);
	}

	@Unique
	private int afterburner$checkBox(int x0, int y0, int x1, int y1) {
		if (x0 < 0 || y0 < 0 || x1 > originalImage.getWidth() || y1 > originalImage.getHeight()) {
			throw new IllegalArgumentException("Cannot compute translucency out of bounds: [" + x0 + ", " + y0 + ", " + x1 + ", " + y1 + "] in "
					+ originalImage.getWidth() + "x" + originalImage.getHeight() + " image");
		}
		return 0;
	}

	@Inject(method = "uploadFirstFrame", at = @At("HEAD"))
	private void afterburner$noUpload(CallbackInfo ci) {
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

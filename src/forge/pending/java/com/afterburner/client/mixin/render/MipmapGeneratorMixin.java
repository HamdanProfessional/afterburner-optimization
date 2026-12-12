package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.FastMipmaps;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MipmapGenerator.class)
public class MipmapGeneratorMixin {
	@WrapMethod(method = "generateMipLevels")
	private static NativeImage[] afterburner$fastMips(Identifier name, NativeImage[] currentMips, int newMipLevel, MipmapStrategy strategy, float alphaCutoffBias,
			Operation<NativeImage[]> original) {
		if (MixinFailures.failed(Features.FAST_MIPMAPS) || !FastMipmaps.usable()) {
			return original.call(name, currentMips, newMipLevel, strategy, alphaCutoffBias);
		}
		if (FastMipmaps.CHECK && currentMips.length == 1) {
			NativeImage copy = new NativeImage(currentMips[0].getWidth(), currentMips[0].getHeight(), false);
			copy.copyFrom(currentMips[0]);
			NativeImage[] fast = FastMipmaps.generate(name, currentMips, newMipLevel, strategy, alphaCutoffBias);
			if (fast != null) {
				NativeImage[] reference = original.call(name, new NativeImage[] {copy}, newMipLevel, strategy, alphaCutoffBias);
				FastMipmaps.report(name, fast, reference);
				for (NativeImage image : reference) image.close();
				return fast;
			}
			copy.close();
		}
		NativeImage[] fast = FastMipmaps.generate(name, currentMips, newMipLevel, strategy, alphaCutoffBias);
		return fast != null ? fast : original.call(name, currentMips, newMipLevel, strategy, alphaCutoffBias);
	}
}

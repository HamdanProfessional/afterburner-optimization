package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.FastMipmaps;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MipmapGenerator.class)
public class MipmapGeneratorMixin {
	@WrapMethod(method = "generateMipLevels")
	private static NativeImage[] afterburner$fastMips(Identifier name, NativeImage[] currentMips, int newMipLevel, MipmapStrategy strategy, float alphaCutoffBias,
			Transparency transparency, Operation<NativeImage[]> original) {
		if (MixinFailures.failed(Features.FAST_MIPMAPS) || !FastMipmaps.usable()) {
			return original.call(name, currentMips, newMipLevel, strategy, alphaCutoffBias, transparency);
		}
		if (FastMipmaps.CHECK && currentMips.length == 1 && !currentMips[0].isClosed()) {
			NativeImage copy = new NativeImage(currentMips[0].getWidth(), currentMips[0].getHeight(), false);
			copy.copyFrom(currentMips[0]);
			NativeImage[] fast = FastMipmaps.generate(name, currentMips, newMipLevel, strategy, alphaCutoffBias, transparency);
			if (fast != null) {
				NativeImage[] reference = original.call(name, new NativeImage[] {copy}, newMipLevel, strategy, alphaCutoffBias, transparency);
				FastMipmaps.report(name, fast, reference);
				for (NativeImage image : reference) image.close();
				return fast;
			}
			copy.close();
		}
		NativeImage[] fast = FastMipmaps.generate(name, currentMips, newMipLevel, strategy, alphaCutoffBias, transparency);
		return fast != null ? fast : original.call(name, currentMips, newMipLevel, strategy, alphaCutoffBias, transparency);
	}
}

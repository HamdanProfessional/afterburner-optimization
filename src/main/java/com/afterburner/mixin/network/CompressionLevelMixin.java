package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.zip.Deflater;

@Mixin(CompressionEncoder.class)
public abstract class CompressionLevelMixin {
	@Unique
	private static final int LEVEL = Math.clamp(Integer.getInteger("afterburner.compressionLevel", 4), 1, 9);

	@WrapOperation(method = "<init>", at = @At(value = "NEW", target = "()Ljava/util/zip/Deflater;"))
	private Deflater afterburner$level(Operation<Deflater> original) {
		if (MixinFailures.failed(Features.FAST_COMPRESSION)) return original.call();
		return new Deflater(LEVEL);
	}
}

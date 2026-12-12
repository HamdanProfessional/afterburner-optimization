package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.CompactVertices;
import com.afterburner.client.render.TerrainExtras;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UberGpuBuffer.class)
public class VertexAlignMixin {
	@Shadow
	@Final
	@Mutable
	private int alignSize;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterburner$alignForBoth(CallbackInfo ci) {
		if (alignSize != 28) return;
		if (CompactVertices.ENABLED && !MixinFailures.failed(Features.COMPACT_VERTICES)) alignSize = alignSize * CompactVertices.SIZE / gcd(alignSize, CompactVertices.SIZE);
		if (TerrainExtras.ENABLED) alignSize = alignSize * CompactVertices.WIDE_SIZE / gcd(alignSize, CompactVertices.WIDE_SIZE);
	}

	@Unique
	private static int gcd(int a, int b) {
		return b == 0 ? a : gcd(b, a % b);
	}
}

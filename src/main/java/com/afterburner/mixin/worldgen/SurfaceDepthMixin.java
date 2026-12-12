package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.PositionalRandoms;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MaterialSystem.class)
public abstract class SurfaceDepthMixin {
	@Shadow
	@Final
	private PositionalRandomFactory noiseRandom;
	@Shadow
	@Final
	private Noise surfaceNoise;

	@Inject(method = "getSurfaceDepth", at = @At("HEAD"), cancellable = true)
	private void afterburner$noGenerator(int blockX, int blockZ, CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_NOISE) || !PositionalRandoms.handles(noiseRandom)) return;
		double noiseValue = surfaceNoise.get(blockX, 0.0, blockZ);
		cir.setReturnValue((int) (noiseValue * 2.75 + 3.0 + PositionalRandoms.nextDouble(noiseRandom, blockX, 0, blockZ) * 0.25));
	}
}

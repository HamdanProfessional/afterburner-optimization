package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.FastNoise;
import net.minecraft.SharedConstants;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PerlinNoise.class)
public abstract class FastPerlinMixin extends GradientNoise {
	protected FastPerlinMixin(RandomSource random) {
		super(random);
	}

	@Inject(method = "addToVolume", at = @At("HEAD"), cancellable = true)
	private void afterburner$fastFill(DensityBuffer buffer, DensityVolume volume, double xzScale, double yScale, float amplitude, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_NOISE) || FastNoise.CHECK && FastNoise.VANILLA.get()[0]) return;
		DensityBuffer before = FastNoise.CHECK ? FastNoise.copy(buffer) : null;
		if (((Object) this).getClass() != PerlinNoise.class || SharedConstants.DEBUG_ENABLE_FARLANDS || !afterburner$sameGradients()) return;
		int sizeY = volume.sizeY();
		FastNoise.Scratch s = FastNoise.scratch(sizeY);
		for (int indexY = 0; indexY < sizeY; indexY++) {
			double y = wrap(volume.blockY(indexY) * yScale) + this.offsetY;
			int floorY = Mth.floor(y);
			float relativeY = (float) (y - floorY);
			s.floorY[indexY] = floorY;
			s.alphaY[indexY] = Mth.smoothstep(relativeY);
			s.cornerY[indexY] = relativeY;
		}
		FastNoise.addColumns(s, this.perms, this.offsetX, this.offsetZ, buffer, volume, xzScale, amplitude);
		if (before != null) {
			boolean[] vanilla = FastNoise.VANILLA.get();
			vanilla[0] = true;
			try {
				((PerlinNoise) (Object) this).addToVolume(before, volume, xzScale, yScale, amplitude);
			} finally {
				vanilla[0] = false;
			}
			FastNoise.compare(buffer, before);
		}
		ci.cancel();
	}

	@Unique
	private static boolean afterburner$sameGradients() {
		int known = FastNoise.gradients;
		if (known != 0) return known > 0;
		return FastNoise.gradients(GRADIENT.length, i -> GRADIENT[i].x() == FastNoise.GX[i] && GRADIENT[i].y() == FastNoise.GY[i] && GRADIENT[i].z() == FastNoise.GZ[i]);
	}
}

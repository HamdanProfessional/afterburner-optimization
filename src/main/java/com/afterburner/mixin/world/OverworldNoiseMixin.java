package com.afterburner.mixin.world;

import com.afterburner.world.LimitNoise;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkGeneratorOverworld.class)
public abstract class OverworldNoiseMixin {
	@Shadow
	double[] mainNoiseRegion;

	@WrapOperation(method = "generateHeightmap", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/world/gen/NoiseGeneratorOctaves;generateNoiseOctaves([DIIIIIIDDD)[D"))
	private double[] afterburner$lowerLimit(NoiseGeneratorOctaves noise, double[] array, int x, int y, int z, int xSize, int ySize, int zSize,
			double xScale, double yScale, double zScale, Operation<double[]> original) {
		if (!LimitNoise.usable(noise, mainNoiseRegion, xSize * ySize * zSize, ySize)) {
			return original.call(noise, array, x, y, z, xSize, ySize, zSize, xScale, yScale, zScale);
		}
		return LimitNoise.fill(noise, array, x, y, z, xSize, ySize, zSize, xScale, yScale, zScale, LimitNoise.lowerUsed(mainNoiseRegion));
	}

	@WrapOperation(method = "generateHeightmap", at = @At(value = "INVOKE", ordinal = 2,
			target = "Lnet/minecraft/world/gen/NoiseGeneratorOctaves;generateNoiseOctaves([DIIIIIIDDD)[D"))
	private double[] afterburner$upperLimit(NoiseGeneratorOctaves noise, double[] array, int x, int y, int z, int xSize, int ySize, int zSize,
			double xScale, double yScale, double zScale, Operation<double[]> original) {
		if (!LimitNoise.usable(noise, mainNoiseRegion, xSize * ySize * zSize, ySize)) {
			return original.call(noise, array, x, y, z, xSize, ySize, zSize, xScale, yScale, zScale);
		}
		return LimitNoise.fill(noise, array, x, y, z, xSize, ySize, zSize, xScale, yScale, zScale, LimitNoise.upperUsed(mainNoiseRegion));
	}
}

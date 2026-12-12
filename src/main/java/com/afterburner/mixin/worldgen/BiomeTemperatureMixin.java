package com.afterburner.mixin.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Biome.class)
public abstract class BiomeTemperatureMixin {
	@Shadow
	private float getHeightAdjustedTemperature(BlockPos pos, int seaLevel) {
		throw new AssertionError();
	}

	@Overwrite
	private float getTemperature(BlockPos pos, int seaLevel) {
		return this.getHeightAdjustedTemperature(pos, seaLevel);
	}
}

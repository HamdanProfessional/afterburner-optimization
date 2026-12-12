package com.afterburner.mixin.worldgen;

import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BiomeManager.class)
public interface BiomeManagerAccessor {
	@Accessor("biomeZoomSeed")
	long afterburner$zoomSeed();

	@Accessor("noiseBiomeSource")
	BiomeResolver afterburner$source();
}

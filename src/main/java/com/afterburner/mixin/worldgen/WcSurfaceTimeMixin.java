package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.SurfaceReach;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SurfaceSystem.class)
public abstract class WcSurfaceTimeMixin {
	@WrapMethod(method = "buildSurface")
	private void afterburner$timeSurface(RandomState randomState, BiomeManager biomeManager, Registry<Biome> biomes, boolean useLegacyRandom,
			WorldGenerationContext generation, ChunkAccess chunk, NoiseChunk noiseChunk, SurfaceRules.RuleSource ruleSource, Operation<Void> original) {
		if (!SurfaceReach.TIME) {
			original.call(randomState, biomeManager, biomes, useLegacyRandom, generation, chunk, noiseChunk, ruleSource);
			return;
		}
		long start = SurfaceReach.cpuNow();
		original.call(randomState, biomeManager, biomes, useLegacyRandom, generation, chunk, noiseChunk, ruleSource);
		SurfaceReach.timed(start);
	}
}

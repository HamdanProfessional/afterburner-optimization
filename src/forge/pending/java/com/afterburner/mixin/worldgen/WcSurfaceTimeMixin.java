package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.SurfaceReach;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Set;

@Mixin(MaterialSystem.class)
public abstract class WcSurfaceTimeMixin {
	@WrapMethod(method = "buildSurface")
	private void afterburner$timeSurface(RandomState randomState, BiomeManager biomeManager, WorldGenerationContext generation, ChunkAccess protoChunk,
			NoiseChunk noiseChunk, MaterialRule ruleSource, Set<Holder<Biome>> possibleBiomes, Operation<Void> original) {
		if (!SurfaceReach.TIME) {
			original.call(randomState, biomeManager, generation, protoChunk, noiseChunk, ruleSource, possibleBiomes);
			return;
		}
		long start = SurfaceReach.cpuNow();
		original.call(randomState, biomeManager, generation, protoChunk, noiseChunk, ruleSource, possibleBiomes);
		SurfaceReach.timed(start);
	}
}

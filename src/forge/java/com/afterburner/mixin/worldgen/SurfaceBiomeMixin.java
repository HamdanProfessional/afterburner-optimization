package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeZoom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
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
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

@Mixin(SurfaceSystem.class)
public abstract class SurfaceBiomeMixin {
	@WrapOperation(method = "buildSurface", at = @At(value = "NEW", target = "net/minecraft/world/level/levelgen/SurfaceRules$Context"))
	private SurfaceRules.Context afterburner$giveManager(SurfaceSystem system, RandomState randomState, ChunkAccess chunk, NoiseChunk noiseChunk,
			Function<BlockPos, Holder<Biome>> getter, Registry<Biome> biomes, WorldGenerationContext generationContext,
			Operation<SurfaceRules.Context> original, @Local(argsOnly = true) BiomeManager biomeManager) {
		SurfaceRules.Context context = original.call(system, randomState, chunk, noiseChunk, getter, biomes, generationContext);
		if (!MixinFailures.failed(Features.FAST_SURFACE)) ((BiomeZoom.Receiver) (Object) context).afterburner$setBiomeManager(biomeManager);
		return context;
	}
}

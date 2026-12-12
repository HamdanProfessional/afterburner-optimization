package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeZoom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;
import java.util.function.Function;

@Mixin(MaterialSystem.class)
public abstract class SurfaceBiomeMixin {
	@WrapOperation(method = "buildSurface", at = @At(value = "NEW", target = "net/minecraft/world/level/levelgen/material/MaterialRuleContext"))
	private MaterialRuleContext afterburner$giveManager(MaterialSystem system, RandomState randomState, DensityVolume volume, DensitySamplerSet samplers,
			Function<BlockPos, Holder<Biome>> getter, WorldGenerationContext generationContext, Set<Holder<Biome>> possibleBiomes,
			Operation<MaterialRuleContext> original, @Local(argsOnly = true) BiomeManager biomeManager) {
		MaterialRuleContext context = original.call(system, randomState, volume, samplers, getter, generationContext, possibleBiomes);
		if (!MixinFailures.failed(Features.FAST_SURFACE)) ((BiomeZoom.Receiver) (Object) context).afterburner$setBiomeManager(biomeManager);
		return context;
	}
}

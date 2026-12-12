package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeBuffers;
import com.afterburner.worldgen.BiomeLookup;
import com.afterburner.worldgen.ClimateIndex;
import com.afterburner.worldgen.ClimateSearcher;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(MultiNoiseBiomeSource.class)
public abstract class BiomeResolverMixin {
	@Shadow
	protected abstract Climate.ParameterList<Holder<Biome>> parameters();

	@WrapMethod(method = "createResolverForChunk")
	private BiomeResolver afterburner$resolverForChunk(Climate.Sampler sampler, int minQuartX, int minQuartY, int minQuartZ, int quartSizeX, int quartSizeY, int quartSizeZ,
			Operation<BiomeResolver> original) {
		if (!ClimateIndex.BUFFERS || MixinFailures.failed(Features.FAST_BIOME_SEARCH)) return original.call(sampler, minQuartX, minQuartY, minQuartZ, quartSizeX, quartSizeY, quartSizeZ);
		ClimateIndex index = ((Object) parameters()) instanceof ClimateSearcher searcher ? searcher.afterburner$climateIndex() : null;
		if (index == null) return original.call(sampler, minQuartX, minQuartY, minQuartZ, quartSizeX, quartSizeY, quartSizeZ);
		BiomeResolver vanilla = ClimateIndex.CHECK ? original.call(sampler, minQuartX, minQuartY, minQuartZ, quartSizeX, quartSizeY, quartSizeZ) : null;
		DensityVolume volume = new DensityVolume(quartSizeX, quartSizeY, quartSizeZ, QuartPos.toBlock(minQuartX), QuartPos.toBlock(minQuartY), QuartPos.toBlock(minQuartZ), 4, 4, 4);
		BiomeLookup resolver = new BiomeLookup((BiomeSource) (Object) this, sampler, index, volume, minQuartX, minQuartY, minQuartZ, vanilla);
		BiomeBuffers set = BiomeBuffers.take(volume.size(), resolver);
		DensityBuffer[] b = set.buffers;
		sampler.temperature().sampleVolume(b[0], volume);
		sampler.humidity().sampleVolume(b[1], volume);
		sampler.continentalness().sampleVolume(b[2], volume);
		sampler.erosion().sampleVolume(b[3], volume);
		sampler.depth().sampleVolume(b[4], volume);
		sampler.weirdness().sampleVolume(b[5], volume);
		resolver.set = set;
		return resolver;
	}
}

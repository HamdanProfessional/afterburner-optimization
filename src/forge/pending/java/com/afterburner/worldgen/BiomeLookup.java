package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

public final class BiomeLookup implements BiomeResolver {
	private static boolean warned;
	private final BiomeSource source;
	private final Climate.Sampler sampler;
	private final ClimateIndex index;
	private final DensityVolume volume;
	private final int minQuartX, minQuartY, minQuartZ;
	private final BiomeResolver vanilla;
	public BiomeBuffers set;

	public BiomeLookup(BiomeSource source, Climate.Sampler sampler, ClimateIndex index, DensityVolume volume, int minQuartX, int minQuartY, int minQuartZ, BiomeResolver vanilla) {
		this.source = source;
		this.sampler = sampler;
		this.index = index;
		this.volume = volume;
		this.minQuartX = minQuartX;
		this.minQuartY = minQuartY;
		this.minQuartZ = minQuartZ;
		this.vanilla = vanilla;
	}

	@SuppressWarnings("unchecked")
	@Override
	public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
		BiomeBuffers set = this.set;
		if (set == null || set.owner != this) {
			if (!warned) {
				warned = true;
				Afterburner.LOGGER.warn("A biome lookup was asked after its thread made another; it samples the noise per spot instead");
			}
			return source.createResolver(sampler).getNoiseBiome(quartX, quartY, quartZ);
		}
		DensityBuffer[] b = set.buffers;
		int i = volume.indexUnchecked(quartX - minQuartX, quartY - minQuartY, quartZ - minQuartZ);
		if (vanilla == null) return (Holder<Biome>) index.search(b[0].get(i), b[1].get(i), b[2].get(i), b[3].get(i), b[4].get(i), b[5].get(i));
		Object start = index.last();
		index.search(b[0].get(i), b[1].get(i), b[2].get(i), b[3].get(i), b[4].get(i), b[5].get(i));
		Object ours = index.last();
		index.restore(start);
		Holder<Biome> answer = vanilla.getNoiseBiome(quartX, quartY, quartZ);
		ClimateIndex.compare(ours, index.last());
		return answer;
	}
}

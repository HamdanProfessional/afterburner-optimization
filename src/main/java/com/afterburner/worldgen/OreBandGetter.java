package com.afterburner.worldgen;

import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class OreBandGetter implements MaterialRules.DensityGetter {
	private final MaterialRuleContext context;
	private final DensitySampler.Bound sampler;
	private final DensityVolume volume;
	private final OreBands.@Nullable Band band;
	private final List<OreBands.Band> seenBands;
	private final boolean unitSteps;
	private @Nullable ReusableBuffer buffer;
	private @Nullable DensityVolume filled;
	private boolean full;

	public OreBandGetter(MaterialRuleContext context, DensitySampler.Bound sampler, DensityVolume volume, OreBands.@Nullable Band band, List<OreBands.Band> seenBands) {
		this.context = context;
		this.sampler = sampler;
		this.volume = volume;
		this.band = band;
		this.seenBands = seenBands;
		this.unitSteps = volume.stepBlockX() == 1 && volume.stepBlockY() == 1 && volume.stepBlockZ() == 1;
		if (band != null) fill(band.lo(), band.hi());
	}

	@Override
	public float get() {
		int x = context.blockX(), y = context.blockY(), z = context.blockZ();
		DensityVolume part = this.filled;
		ReusableBuffer done = this.buffer;
		if (part != null && done != null && unitSteps && (band == null || y >= band.lo() && y < band.hi())) {
			int index = part.indexOfBlock(x, y, z);
			if (index != -1) return done.get(index);
		}
		if (volume.indexOfBlock(x, y, z) == -1) return sampler.sampleValue(x, y, z);
		if (band != null && (y < band.lo() || y >= band.hi())) return band.outside();
		ReusableBuffer buffer = this.buffer;
		if (buffer == null && !full) {
			OreBands.Band union = OreBands.union(seenBands);
			if (union == null) fillAll();
			else fill(union.lo(), union.hi());
			buffer = this.buffer;
		}
		int index = filled == null ? -1 : filled.indexOfBlock(x, y, z);
		if (index == -1) {
			if (!full) fillAll();
			buffer = this.buffer;
			index = filled.indexOfBlock(x, y, z);
		}
		return buffer.get(index);
	}

	private void fill(int lo, int hi) {
		int start = Math.max(Math.floorDiv(lo, OreBands.ALIGN) * OreBands.ALIGN, volume.minBlockY());
		int end = Math.min(Math.floorDiv(hi + OreBands.ALIGN - 1, OreBands.ALIGN) * OreBands.ALIGN, volume.maxBlockY() + 1);
		if (end <= start) return;
		work(start, end);
		full = start == volume.minBlockY() && end == volume.maxBlockY() + 1;
	}

	private void fillAll() {
		buffer = null;
		work(volume.minBlockY(), volume.maxBlockY() + 1);
		full = true;
	}

	private void work(int start, int end) {
		DensityVolume part = new DensityVolume(volume.sizeX(), end - start, volume.sizeZ(), volume.minBlockX(), start, volume.minBlockZ());
		ReusableBuffer taken = buffer == null || buffer.capacity() < part.size() ? OreScratch.take(part.size()) : buffer.resize(part.size());
		sampler.sampleVolume(taken, part);
		buffer = taken;
		filled = part;
	}
}

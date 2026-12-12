package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.SurfacePrefill;
import com.afterburner.worldgen.WaFill;
import com.afterburner.worldgen.WaSection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class WaFillMixin {
	@Shadow
	@Final
	private Holder<NoiseGeneratorSettings> settings;

	@Shadow
	protected abstract BlockState debugPreliminarySurfaceLevel(NoiseChunk noiseChunk, int posX, int posY, int posZ, BlockState state);

	@WrapMethod(method = "doFill")
	private void afterburner$fill(NoiseChunk noiseChunk, ChunkAccess chunk, Operation<Void> original) {
		if (WaFill.TIMES) {
			long start = WaFill.cpuNow();
			try {
				this.afterburner$fill2(noiseChunk, chunk, original);
			} finally {
				WaFill.addTime(start);
			}
		} else {
			this.afterburner$fill2(noiseChunk, chunk, original);
		}
	}

	@Unique
	private void afterburner$fill2(NoiseChunk noiseChunk, ChunkAccess chunk, Operation<Void> original) {
		if (!WaFill.READY || MixinFailures.failed(Features.FAST_FILL)) {
			original.call(noiseChunk, chunk);
			return;
		}
		SurfacePrefill.Plan prefill = SurfacePrefill.forFill(chunk, this.settings.value(), (NoiseBasedChunkGenerator) (Object) this);
		if (!WaFill.CHECK) {
			this.afterburner$fast(noiseChunk, chunk, null, prefill);
		} else {
			this.afterburner$checked(noiseChunk, chunk, prefill);
		}
		if (prefill != null) ((SurfacePrefill.PrefilledChunk) chunk).afterburner$setPrefill(prefill);
	}

	@Unique
	private void afterburner$checked(NoiseChunk noiseChunk, ChunkAccess chunk, SurfacePrefill.@Nullable Plan prefill) {
		Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		LevelChunkSection[] sections = chunk.getSections();
		LevelChunkSection[] before = new LevelChunkSection[sections.length];
		for (int i = 0; i < sections.length; i++) before[i] = sections[i].copy();
		long[] oceanBefore = java.util.Arrays.copyOf(oceanFloor.getRawData(), oceanFloor.getRawData().length);
		long[] surfaceBefore = java.util.Arrays.copyOf(worldSurface.getRawData(), worldSurface.getRawData().length);

		LongArrayList fastMarks = new LongArrayList();
		this.afterburner$fast(noiseChunk, chunk, fastMarks, prefill);
		long[] oceanFast = java.util.Arrays.copyOf(oceanFloor.getRawData(), oceanFloor.getRawData().length);
		long[] surfaceFast = java.util.Arrays.copyOf(worldSurface.getRawData(), worldSurface.getRawData().length);

		LevelChunkSection[] fast = java.util.Arrays.copyOf(sections, sections.length);
		System.arraycopy(before, 0, sections, 0, sections.length);
		oceanFloor.setRawData(chunk, Heightmap.Types.OCEAN_FLOOR_WG, oceanBefore);
		worldSurface.setRawData(chunk, Heightmap.Types.WORLD_SURFACE_WG, surfaceBefore);
		LongArrayList vanillaMarks = new LongArrayList();
		this.afterburner$vanilla(noiseChunk, chunk, vanillaMarks, prefill);

		String difference = null;
		for (int i = 0; i < sections.length && difference == null; i++) difference = WaFill.compareSections(i, sections[i], fast[i]);
		if (difference == null && !Arrays.equals(oceanFloor.getRawData(), oceanFast)) difference = "ocean floor heightmap";
		if (difference == null && !Arrays.equals(worldSurface.getRawData(), surfaceFast)) difference = "world surface heightmap";
		if (difference == null && !vanillaMarks.equals(fastMarks)) difference = "post-processing marks " + vanillaMarks.size() + " vs " + fastMarks.size();
		WaFill.chunkDone(chunk.getPos().toString(), difference);

		System.arraycopy(fast, 0, sections, 0, sections.length);
		oceanFloor.setRawData(chunk, Heightmap.Types.OCEAN_FLOOR_WG, oceanFast);
		worldSurface.setRawData(chunk, Heightmap.Types.WORLD_SURFACE_WG, surfaceFast);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < fastMarks.size(); i++) chunk.markPosForPostProcessing(pos.set(fastMarks.getLong(i)));
	}

	@Unique
	private void afterburner$fast(NoiseChunk noiseChunk, ChunkAccess chunk, LongArrayList marks, SurfacePrefill.@Nullable Plan prefill) {
		Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		Aquifer aquifer = noiseChunk.aquifer();
		BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
		DensityVolume volume = noiseChunk.volume();
		DensitySampler.Bound finalDensity = noiseChunk.cachingSamplers().get(this.settings.value().noiseRouter().finalDensity());
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState defaultBlock = this.settings.value().defaultBlock();
		BlockState[] prefillBlocks = prefill == null ? null : prefill.blocks();
		int prefillMinY = prefill == null ? 0 : prefill.minY();

		try (ScopedDensityBuffer densityBuffer = finalDensity.sampleVolume(volume)) {
			for (int z = 0; z < volume.sizeZ(); z++) {
				int blockZ = volume.blockZ(z);

				for (int x = 0; x < volume.sizeX(); x++) {
					int blockX = volume.blockX(x);
					int oceanFirst = oceanFloor.getFirstAvailable(x, z);
					int surfaceFirst = worldSurface.getFirstAvailable(x, z);
					BlockState runState = null;
					LevelChunkSection runSection = null;
					int runTop = 0;
					int runCount = 0;

					for (int y = volume.sizeY() - 1; y >= 0; y--) {
						int blockY = volume.blockY(y);
						LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(blockY));
						float density = densityBuffer.get(volume.indexUnchecked(x, y, z));
						BlockState state = aquifer.computeSubstance(blockX, blockY, blockZ, density);
						if (state == null) {
							state = defaultBlock;
							if (prefillBlocks != null) {
								int index = blockY - prefillMinY;
								if (index >= 0 && index < prefillBlocks.length && prefillBlocks[index] != null) state = prefillBlocks[index];
							}
						}

						state = this.debugPreliminarySurfaceLevel(noiseChunk, blockX, blockY, blockZ, state);
						if (state != air) {
							if (state == runState && section == runSection) {
								runCount++;
							} else {
								if (runCount > 0) ((WaSection) runSection).afterburner$setRun(x, runTop, z, runCount, runState);
								runState = state;
								runSection = section;
								runTop = SectionPos.sectionRelative(blockY);
								runCount = 1;
							}

							if (blockY > oceanFirst - 2 && oceanFloor.update(x, blockY, z, state)) oceanFirst = oceanFloor.getFirstAvailable(x, z);
							if (blockY > surfaceFirst - 2 && worldSurface.update(x, blockY, z, state)) surfaceFirst = worldSurface.getFirstAvailable(x, z);
							if (aquifer.shouldScheduleFluidUpdate() && !state.getFluidState().isEmpty()) {
								blockPos.set(blockX, blockY, blockZ);
								if (marks != null) marks.add(blockPos.asLong());
								else chunk.markPosForPostProcessing(blockPos);
							}
						} else if (runCount > 0) {
							((WaSection) runSection).afterburner$setRun(x, runTop, z, runCount, runState);
							runState = null;
							runSection = null;
							runCount = 0;
						}
					}

					if (runCount > 0) ((WaSection) runSection).afterburner$setRun(x, runTop, z, runCount, runState);
				}
			}
		}
	}

	@Unique
	private void afterburner$vanilla(NoiseChunk noiseChunk, ChunkAccess chunk, LongArrayList marks, SurfacePrefill.@Nullable Plan prefill) {
		Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		Aquifer aquifer = noiseChunk.aquifer();
		BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
		DensityVolume volume = noiseChunk.volume();
		DensitySampler.Bound finalDensity = noiseChunk.cachingSamplers().get(this.settings.value().noiseRouter().finalDensity());
		BlockState air = Blocks.AIR.defaultBlockState();

		try (ScopedDensityBuffer densityBuffer = finalDensity.sampleVolume(volume)) {
			for (int z = 0; z < volume.sizeZ(); z++) {
				int blockZ = volume.blockZ(z);

				for (int x = 0; x < volume.sizeX(); x++) {
					int blockX = volume.blockX(x);

					for (int y = volume.sizeY() - 1; y >= 0; y--) {
						int blockY = volume.blockY(y);
						LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(blockY));
						float density = densityBuffer.get(volume.indexUnchecked(x, y, z));
						BlockState state = aquifer.computeSubstance(blockX, blockY, blockZ, density);
						if (state == null) {
							state = this.settings.value().defaultBlock();
							BlockState prefilled = prefill == null ? null : prefill.at(blockY);
							if (prefilled != null) state = prefilled;
						}

						state = this.debugPreliminarySurfaceLevel(noiseChunk, blockX, blockY, blockZ, state);
						if (state != air) {
							section.setBlockState(x, SectionPos.sectionRelative(blockY), z, state, false);
							oceanFloor.update(x, blockY, z, state);
							worldSurface.update(x, blockY, z, state);
							if (aquifer.shouldScheduleFluidUpdate() && !state.getFluidState().isEmpty()) {
								blockPos.set(blockX, blockY, blockZ);
								marks.add(blockPos.asLong());
							}
						}
					}
				}
			}
		}
	}
}

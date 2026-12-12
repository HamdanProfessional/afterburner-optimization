package com.afterburner.spawn;

import com.afterburner.mixin.spawn.SpawnCostAccessor;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

public final class SpawnCosts {
	private static final Map<ServerLevel, SpawnCosts> LEVELS = new WeakHashMap<>();

	private final Biome noCosts;
	private volatile boolean some;

	private SpawnCosts(ServerLevel level) {
		Biome sample = null;
		boolean some = false;
		for (Holder<Biome> holder : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
			Biome biome = holder.value();
			if (costly(biome)) some = true;
			else if (sample == null) sample = biome;
		}
		this.noCosts = sample;
		this.some = some || sample == null;
	}

	public static SpawnCosts of(ServerLevel level) {
		synchronized (LEVELS) {
			return LEVELS.computeIfAbsent(level, SpawnCosts::new);
		}
	}

	public static @Nullable SpawnCosts of(ChunkAccess chunk) {
		return chunk.levelHeightAccessor instanceof ServerLevel level ? of(level) : null;
	}

	public Biome roughBiome(BlockPos pos, ChunkAccess chunk, Operation<Biome> original) {
		if (some) return original.call(pos, chunk);
		if (SpawnLookups.CHECK) SpawnLookups.checkCost(!costly(original.call(pos, chunk)));
		return noCosts;
	}

	public static boolean noneAnywhere(ServerLevel level) {
		return !of(level).some;
	}

	public static void arrived(ServerLevel level, ChunkAccess chunk) {
		SpawnCosts costs = of(level);
		if (costs.some) return;
		for (LevelChunkSection section : chunk.getSections()) {
			if (section.getBiomes().maybeHas(biome -> costly(biome.value()))) {
				costs.some = true;
				return;
			}
		}
	}

	private static boolean costly(Biome biome) {
		return !((SpawnCostAccessor) (Object) biome.getMobSettings()).afterburner$costs().isEmpty();
	}
}

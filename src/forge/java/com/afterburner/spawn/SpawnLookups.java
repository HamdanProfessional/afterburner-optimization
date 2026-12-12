package com.afterburner.spawn;

import com.afterburner.Afterburner;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicLong;

public final class SpawnLookups {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkSpawning");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	private static @Nullable Thread thread;
	private static @Nullable ServerLevel level;
	private static @Nullable MobCategory category;
	private static MobSpawnSettings.@Nullable SpawnerData picked;
	private static long pos;

	private SpawnLookups() {
	}

	public static void picked(ServerLevel level, MobCategory category, MobSpawnSettings.SpawnerData picked, BlockPos at) {
		SpawnLookups.thread = Thread.currentThread();
		SpawnLookups.level = level;
		SpawnLookups.category = category;
		SpawnLookups.picked = picked;
		SpawnLookups.pos = at.asLong();
	}

	public static boolean justPicked(ServerLevel level, MobCategory category, MobSpawnSettings.SpawnerData data, BlockPos at) {
		boolean same = picked == data && thread == Thread.currentThread() && SpawnLookups.level == level
				&& SpawnLookups.category == category && pos == at.asLong();
		forget();
		return same;
	}

	public static void forget() {
		thread = null;
		level = null;
		category = null;
		picked = null;
	}

	public static void check(boolean vanilla) {
		CHECKED.incrementAndGet();
		if (!vanilla && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Spawn check failed: vanilla says the mob just picked may not spawn at its spot");
		}
	}

	public static void checkCost(boolean none) {
		CHECKED.incrementAndGet();
		if (!none && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Spawn check failed: vanilla finds a spawn cost where it was skipped as none");
		}
	}

	public static String summary() {
		return "spawn check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different";
	}
}

package com.afterburner.entity;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

public final class DimensionItems {
	public static final int VANILLA_LIFETIME = 6000;
	public static final double VANILLA_RADIUS = 0.5;

	private DimensionItems() {
	}

	public static int lifetime(Level level) {
		return (int) DimensionSettings.get(level, "itemLifetimeTicks", VANILLA_LIFETIME, 60, 72000);
	}

	public static double mergeRadius(Level level) {
		return DimensionSettings.get(level, "itemMergeRadius", VANILLA_RADIUS, VANILLA_RADIUS, 8);
	}

	public static int itemsPerChunk(Level level) {
		return (int) DimensionSettings.get(level, "itemsPerChunk", 0, 0, 100000);
	}

	public static void enforceLimit(ItemEntity item, int limit) {
		Level level = item.level();
		ChunkPos chunk = item.chunkPosition();
		AABB column = new AABB(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(), chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
		List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, column);
		int excess = items.size() - limit;
		if (excess <= 0) return;
		items.sort((a, b) -> Integer.compare(b.tickCount, a.tickCount));
		for (int i = 0; i < excess; i++) items.get(i).discard();
	}
}

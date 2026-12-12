package com.afterburner.collision;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

public final class RestingItems {
	public static final class Cache {
		private boolean valid;
		private boolean free;
		private double minX, minY, minZ, maxX, maxY, maxZ;
		private SectionRegion.Snapshot region;
	}

	private RestingItems() {
	}

	public static boolean noBlockCollision(ServerLevel level, ItemEntity item, AABB box, Cache cache) {
		if (cache.valid && cache.minX == box.minX && cache.minY == box.minY && cache.minZ == box.minZ
				&& cache.maxX == box.maxX && cache.maxY == box.maxY && cache.maxZ == box.maxZ && cache.region.stillValid()) {
			if (CollisionCheck.ENABLED) CollisionCheck.result("resting item", cache.free == level.noBlockCollision(item, box, false), "cached " + cache.free + " for " + box);
			return cache.free;
		}
		int minX = Mth.floor(box.minX - 1.0E-7) - 1, maxX = Mth.floor(box.maxX + 1.0E-7) + 1;
		int minY = Mth.floor(box.minY - 1.0E-7) - 1, maxY = Mth.floor(box.maxY + 1.0E-7) + 1;
		int minZ = Mth.floor(box.minZ - 1.0E-7) - 1, maxZ = Mth.floor(box.maxZ + 1.0E-7) + 1;
		SectionRegion region = SectionRegion.of(level, minX, minY, minZ, maxX, maxY, maxZ);
		if (region == null) return level.noBlockCollision(item, box, false);
		boolean free = level.noBlockCollision(item, box, false);
		cache.valid = !region.hasShulkerBox() && !region.hasMovingPiston();
		cache.free = free;
		cache.minX = box.minX;
		cache.minY = box.minY;
		cache.minZ = box.minZ;
		cache.maxX = box.maxX;
		cache.maxY = box.maxY;
		cache.maxZ = box.maxZ;
		cache.region = region.snapshot();
		return free;
	}
}

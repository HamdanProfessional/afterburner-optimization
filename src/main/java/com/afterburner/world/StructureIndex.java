package com.afterburner.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureStart;

public final class StructureIndex {
	private static final int SHIFT = 6;
	private static final int MAX_CELLS = 4096;
	private static final StructureStart[] NONE = new StructureStart[0];

	private final Long2ObjectMap<StructureStart> source;
	private final int size;
	private final Long2ObjectOpenHashMap<StructureStart[]> cells;

	private StructureIndex(Long2ObjectMap<StructureStart> source, int size, Long2ObjectOpenHashMap<StructureStart[]> cells) {
		this.source = source;
		this.size = size;
		this.cells = cells;
	}

	public boolean current(Long2ObjectMap<StructureStart> map) {
		return map == source && map.size() == size;
	}

	public boolean usable() {
		return cells != null;
	}

	public StructureStart[] near(BlockPos pos) {
		StructureStart[] here = cells.get(key(pos.getX() >> SHIFT, pos.getZ() >> SHIFT));
		return here == null ? NONE : here;
	}

	public static StructureIndex build(Long2ObjectMap<StructureStart> map) {
		Long2ObjectOpenHashMap<List<StructureStart>> lists = new Long2ObjectOpenHashMap<>();
		for (StructureStart start : map.values()) {
			StructureBoundingBox box = start == null ? null : start.getBoundingBox();
			if (box == null || box.minX > box.maxX || box.minZ > box.maxZ) continue;
			int x0 = box.minX >> SHIFT, x1 = box.maxX >> SHIFT, z0 = box.minZ >> SHIFT, z1 = box.maxZ >> SHIFT;
			if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) > MAX_CELLS) return new StructureIndex(map, map.size(), null);
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					long key = key(x, z);
					List<StructureStart> list = lists.get(key);
					if (list == null) lists.put(key, list = new ArrayList<>(2));
					list.add(start);
				}
			}
		}
		Long2ObjectOpenHashMap<StructureStart[]> cells = new Long2ObjectOpenHashMap<>(lists.size());
		for (Long2ObjectMap.Entry<List<StructureStart>> entry : lists.long2ObjectEntrySet()) {
			cells.put(entry.getLongKey(), entry.getValue().toArray(NONE));
		}
		return new StructureIndex(map, map.size(), cells);
	}

	private static long key(int x, int z) {
		return (long) x << 32 | (z & 0xFFFFFFFFL);
	}
}

package com.afterburner.light;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.chunk.DataLayer;
import org.jspecify.annotations.Nullable;

public final class LightSnapshots {
	private static final DataLayer GONE = new DataLayer();
	private static final int MIN_OVERLAY = 1024;
	private static final int OVERLAY_SHIFT = 3;
	private static final ThreadLocal<Long2ObjectOpenHashMap<DataLayer>> PENDING = new ThreadLocal<>();

	private @Nullable Long2ObjectOpenHashMap<DataLayer> base;
	private Long2ObjectOpenHashMap<DataLayer> changes = new Long2ObjectOpenHashMap<>();

	public boolean prepare(Long2ObjectOpenHashMap<DataLayer> updating, LongSet changed) {
		Long2ObjectOpenHashMap<DataLayer> base = this.base;
		if (base == null) return false;
		int size = this.changes.size() + changed.size();
		if (size > Math.max(MIN_OVERLAY, base.size() >> OVERLAY_SHIFT)) return false;
		Long2ObjectOpenHashMap<DataLayer> next = new Long2ObjectOpenHashMap<>(size);
		for (LongIterator it = this.changes.keySet().iterator(); it.hasNext(); ) put(next, updating, it.nextLong());
		for (LongIterator it = changed.iterator(); it.hasNext(); ) put(next, updating, it.nextLong());
		this.changes = next;
		Overlay overlay = new Overlay(base, next);
		if (CHECK) check(overlay, updating, base);
		PENDING.set(overlay);
		return true;
	}

	private static final boolean CHECK = Boolean.getBoolean("afterburner.lightSnapshotsCheck");
	private static long checks, mismatches;

	private static void check(Overlay overlay, Long2ObjectOpenHashMap<DataLayer> updating, Long2ObjectOpenHashMap<DataLayer> base) {
		int wrong = 0;
		for (Long2ObjectMap.Entry<DataLayer> e : Long2ObjectMaps.fastIterable(updating)) {
			if (overlay.get(e.getLongKey()) != e.getValue() || !overlay.containsKey(e.getLongKey())) wrong++;
		}
		for (LongIterator it = base.keySet().iterator(); it.hasNext(); ) {
			long k = it.nextLong();
			if (!updating.containsKey(k) && (overlay.containsKey(k) || overlay.get(k) != null)) wrong++;
		}
		checks++;
		mismatches += wrong;
		if (wrong > 0 || checks % 500 == 0) {
			org.slf4j.LoggerFactory.getLogger("afterburner").info("[Afterburner] light snapshot check: {} snapshots, {} wrong sections (this one {})", checks, mismatches, wrong);
		}
	}

	private static void put(Long2ObjectOpenHashMap<DataLayer> into, Long2ObjectOpenHashMap<DataLayer> updating, long section) {
		DataLayer layer = updating.get(section);
		into.put(section, layer == null ? GONE : layer);
	}

	public void copied(Long2ObjectOpenHashMap<DataLayer> full) {
		this.base = full;
		this.changes = new Long2ObjectOpenHashMap<>();
	}

	public static @Nullable Long2ObjectOpenHashMap<DataLayer> pending() {
		return PENDING.get();
	}

	public static void clearPending() {
		PENDING.remove();
	}

	static final class Overlay extends Long2ObjectOpenHashMap<DataLayer> {
		private final Long2ObjectOpenHashMap<DataLayer> base;
		private final Long2ObjectOpenHashMap<DataLayer> changes;

		Overlay(Long2ObjectOpenHashMap<DataLayer> base, Long2ObjectOpenHashMap<DataLayer> changes) {
			super(0);
			this.base = base;
			this.changes = changes;
		}

		@Override
		public DataLayer get(long section) {
			DataLayer changed = this.changes.get(section);
			if (changed == null) return this.base.get(section);
			return changed == GONE ? null : changed;
		}

		@Override
		public boolean containsKey(long section) {
			DataLayer changed = this.changes.get(section);
			if (changed == null) return this.base.containsKey(section);
			return changed != GONE;
		}

		@Override
		public int size() {
			return this.base.size();
		}
	}
}

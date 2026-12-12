package com.afterburner.ai;

import com.afterburner.mixin.ai.PoiSectionAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class PoiSquare extends Spliterators.AbstractSpliterator<PoiRecord> {
	private final PoiColumns storage;
	private final Predicate<Holder<PoiType>> types;
	private final Predicate<? super PoiRecord> occupancy;
	private final BlockPos center;
	private final int centerX, centerY, centerZ, radius;
	private final boolean round;
	private final int radiusSqr;
	private final int minChunkX, minChunkZ, maxChunkX, maxChunkZ;
	private final int minSection, sectionCount;
	private long columnSqr;

	private boolean started;
	private int chunkX, chunkZ;
	private int section;
	private Optional<?> @Nullable [] column;
	private @Nullable Iterator<Map.Entry<Holder<PoiType>, Set<PoiRecord>>> typeIterator;
	private @Nullable Iterator<PoiRecord> recordIterator;

	public PoiSquare(PoiColumns storage, Predicate<Holder<PoiType>> types, BlockPos center, int radius, Predicate<? super PoiRecord> occupancy) {
		this(storage, types, center, radius, occupancy, false);
	}

	public PoiSquare(PoiColumns storage, Predicate<Holder<PoiType>> types, BlockPos center, int radius, Predicate<? super PoiRecord> occupancy, boolean round) {
		super(Long.MAX_VALUE, 0);
		this.storage = storage;
		this.types = types;
		this.occupancy = occupancy;
		this.center = center;
		this.centerX = center.getX();
		this.centerY = center.getY();
		this.centerZ = center.getZ();
		this.radius = radius;
		this.round = round;
		this.radiusSqr = radius * radius;
		int chunkRadius = Math.floorDiv(radius, 16) + 1;
		int chunkX = SectionPos.blockToSectionCoord(centerX), chunkZ = SectionPos.blockToSectionCoord(centerZ);
		this.minChunkX = Math.max(chunkX - chunkRadius, (int) ((centerX - (long) radius) >> 4));
		this.minChunkZ = Math.max(chunkZ - chunkRadius, (int) ((centerZ - (long) radius) >> 4));
		this.maxChunkX = Math.min(chunkX + chunkRadius, (int) ((centerX + (long) radius) >> 4));
		this.maxChunkZ = Math.min(chunkZ + chunkRadius, (int) ((centerZ + (long) radius) >> 4));
		this.minSection = storage.afterburner$minSection();
		this.sectionCount = storage.afterburner$sectionCount();
		this.section = sectionCount;
	}

	@Override
	public boolean tryAdvance(Consumer<? super PoiRecord> action) {
		while (true) {
			Iterator<PoiRecord> records = recordIterator;
			if (records != null) {
				while (records.hasNext()) {
					PoiRecord record = records.next();
					if (occupancy.test(record)) {
						BlockPos pos = record.getPos();
						if (Math.abs(pos.getX() - centerX) <= radius && Math.abs(pos.getZ() - centerZ) <= radius
								&& (!round || pos.distSqr(center) <= radiusSqr)) {
							action.accept(record);
							return true;
						}
					}
				}
				recordIterator = null;
			}
			Iterator<Map.Entry<Holder<PoiType>, Set<PoiRecord>>> entries = typeIterator;
			if (entries != null) {
				while (entries.hasNext()) {
					Map.Entry<Holder<PoiType>, Set<PoiRecord>> entry = entries.next();
					if (types.test(entry.getKey())) {
						recordIterator = entry.getValue().iterator();
						break;
					}
				}
				if (recordIterator != null) continue;
				typeIterator = null;
			}
			if (!nextSection()) return false;
		}
	}

	private boolean nextSection() {
		while (true) {
			if (section >= sectionCount && !nextColumn()) return false;
			int index = section++;
			if (round) {
				long dy = gap(centerY, (minSection + index) << 4);
				if (columnSqr + dy * dy > radiusSqr) continue;
			}
			Optional<?> found = column != null ? column[index] : null;
			if (found == null) {
				found = storage.afterburner$getOrLoad(SectionPos.asLong(chunkX, minSection + index, chunkZ));
				column = storage.afterburner$column(ChunkPos.asLong(chunkX, chunkZ));
			}
			if (found.isPresent()) {
				typeIterator = ((PoiSectionAccessor) (PoiSection) found.get()).afterburner$byType().entrySet().iterator();
				return true;
			}
		}
	}

	private boolean nextColumn() {
		do {
			if (!started) {
				started = true;
				chunkX = minChunkX;
				chunkZ = minChunkZ;
			} else if (chunkX == maxChunkX) {
				if (chunkZ == maxChunkZ) return false;
				chunkX = minChunkX;
				chunkZ++;
			} else {
				chunkX++;
			}
			long dx = gap(centerX, chunkX << 4), dz = gap(centerZ, chunkZ << 4);
			columnSqr = dx * dx + dz * dz;
		} while (round && columnSqr > radiusSqr);
		section = 0;
		column = storage.afterburner$column(ChunkPos.asLong(chunkX, chunkZ));
		return true;
	}

	private static long gap(int coordinate, int min) {
		return Math.max(0L, Math.max((long) min - coordinate, (long) coordinate - (min + 15L)));
	}
}

package com.afterburner.redstone;

import com.afterburner.Afterburner;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

public final class RsWireCount {
	private static final Long2LongOpenHashMap LAST = new Long2LongOpenHashMap();
	private static final Long2LongOpenHashMap LAST_SECTIONS = new Long2LongOpenHashMap();
	private static long sameSections, sameSectionsNoEntity, sameSectionsButDifferentReads;
	private static long total, same, sameNoEntity, sameResultAsBefore, reads, sameReads;

	private RsWireCount() {
	}

	public static void record(long pos, long signature, long sections, int strength, int readCount, boolean entities) {
		total++;
		reads += readCount;
		long beforeSections = LAST_SECTIONS.put(pos, sections);
		long before = LAST.put(pos, signature);
		if (beforeSections == sections && sections != -1) {
			sameSections++;
			if (!entities) sameSectionsNoEntity++;
			if (before != signature) sameSectionsButDifferentReads++;
		}
		if (before == signature) {
			same++;
			sameReads += readCount;
			if (!entities) sameNoEntity++;
		}
		if (total % 20000 == 0) Afterburner.LOGGER.info(summary());
	}

	public static String summary() {
		return String.format("Wire evaluations: %,d, same reads as the last at that wire: %,d (%.1f%%), of those with no block entity read: %,d (%.1f%%); reads per evaluation %.1f, wires seen %,d; chunk sections around unchanged since the last: %,d (%.1f%%), without a block entity read: %,d (%.1f%%), but the reads differed (must be 0): %,d",
				total, same, 100.0 * same / Math.max(1, total), sameNoEntity, 100.0 * sameNoEntity / Math.max(1, total), (double) reads / Math.max(1, total), LAST.size(),
				sameSections, 100.0 * sameSections / Math.max(1, total), sameSectionsNoEntity, 100.0 * sameSectionsNoEntity / Math.max(1, total), sameSectionsButDifferentReads);
	}
}

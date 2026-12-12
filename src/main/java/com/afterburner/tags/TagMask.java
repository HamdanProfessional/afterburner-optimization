package com.afterburner.tags;

import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Set;

public final class TagMask {
	static final int MAX_WORDS = 8;
	static final long[] NO_BITS = new long[0];

	public final Set<?> of;
	public final @Nullable ResourceKey<?> registry;
	private final int base;
	private final long @Nullable [] bits;
	private final int @Nullable [] sorted;

	TagMask(Set<?> of, @Nullable ResourceKey<?> registry, int base, long @Nullable [] bits, int @Nullable [] sorted) {
		this.of = of;
		this.registry = registry;
		this.base = base;
		this.bits = bits;
		this.sorted = sorted;
	}

	public boolean has(int id) {
		long[] bits = this.bits;
		if (bits != null) {
			int word = (id >>> 6) - base;
			return word >= 0 && word < bits.length && (bits[word] & 1L << id) != 0;
		}
		return Arrays.binarySearch(sorted, id) >= 0;
	}
}

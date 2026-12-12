package com.afterburner.tags;

import com.afterburner.Afterburner;
import com.afterburner.worldgen.CheckReports;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public final class TagMasks {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkTagMasks");
	private static final Object LOCK = new Object();
	private static final Map<ResourceKey<?>, int[]> NEXT = new HashMap<>();
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-tag-mask-check"));
	}

	private TagMasks() {
	}

	public static void assign(TagKey<?> key) {
		TagIds ids = (TagIds) (Object) key;
		if (ids.afterburner$tagId() >= 0) return;
		synchronized (LOCK) {
			if (ids.afterburner$tagId() >= 0) return;
			int[] next = NEXT.computeIfAbsent(key.registry(), registry -> new int[1]);
			ids.afterburner$setTagId(next[0]++);
		}
	}

	public static @Nullable TagMask build(Set<?> tags) {
		int size = tags.size();
		int[] ids = new int[size];
		ResourceKey<?> registry = null;
		int count = 0, min = Integer.MAX_VALUE, max = -1;
		synchronized (LOCK) {
			for (Object member : tags) {
				if (!(member instanceof TagKey<?> key) || !(member instanceof TagIds numbered) || count == size) return null;
				int id = numbered.afterburner$tagId();
				if (id < 0) return null;
				if (registry == null) {
					registry = key.registry();
				} else if (registry != key.registry()) {
					return null;
				}
				ids[count++] = id;
				if (id < min) min = id;
				if (id > max) max = id;
			}
		}
		if (count == 0) return new TagMask(tags, null, 0, TagMask.NO_BITS, null);
		int base = min >>> 6, words = (max >>> 6) - base + 1;
		if (words > TagMask.MAX_WORDS) {
			int[] sorted = Arrays.copyOf(ids, count);
			Arrays.sort(sorted);
			return new TagMask(tags, registry, 0, null, sorted);
		}
		long[] bits = new long[words];
		for (int i = 0; i < count; i++) bits[(ids[i] >>> 6) - base] |= 1L << ids[i];
		return new TagMask(tags, registry, base, bits, null);
	}

	public static void compare(boolean masked, boolean vanilla, Object tag) {
		long total = CHECKED.incrementAndGet();
		if (masked != vanilla) {
			long different = DIFFERENT.incrementAndGet();
			if (different <= 5) Afterburner.LOGGER.warn("Tag mask check: {} gave {}, the tag set {}", tag, masked, vanilla);
			Afterburner.LOGGER.info("[Afterburner] {}", summary());
		} else if (Long.bitCount(total) == 1 && total >= 1L << 24) {
			Afterburner.LOGGER.info("[Afterburner] {}", summary());
		}
	}

	public static String summary() {
		return "tag mask check: " + String.format("%,d", CHECKED.get()) + " checks compared, " + DIFFERENT.get() + " different";
	}
}

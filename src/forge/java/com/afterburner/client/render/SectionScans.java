package com.afterburner.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

public final class SectionScans {
	private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> NONE = new ObjectArrayList<>();
	private static final AtomicInteger marked = new AtomicInteger();
	private static final AtomicInteger blockEntityBuilds = new AtomicInteger();

	private static final AtomicInteger lightSwitches = new AtomicInteger(1);
	private static final Long2IntOpenHashMap chunkSwitched = new Long2IntOpenHashMap();
	private static volatile int allSwitched = 1;

	private static final Seen rebuildSeen = new Seen();
	private static int rebuildMarked = -1, rebuildLight = -1;

	private static final Seen blockEntitySeen = new Seen();
	private static int blockEntityStamp = -1;
	private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> WITH_BLOCK_ENTITIES = new ObjectArrayList<>();

	private SectionScans() {
	}

	public static void markedForRebuild() {
		marked.incrementAndGet();
	}

	public static void lightSwitched(long chunk) {
		int n = lightSwitches.incrementAndGet();
		if (!RenderSystem.isOnRenderThread()) {
			allSwitched = n;
		} else if (chunkSwitched.size() >= 1 << 16) {
			chunkSwitched.clear();
			allSwitched = n;
		} else {
			chunkSwitched.put(chunk, n);
		}
	}

	public static void blockEntitiesChanged() {
		blockEntityBuilds.incrementAndGet();
	}

	public static ObjectArrayList<SectionRenderDispatcher.RenderSection> toRebuild(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible) {
		int now = marked.get(), light = lightSwitches.get();
		if (now == rebuildMarked && light == rebuildLight && rebuildSeen.same(visible)) return NONE;
		rebuildMarked = now;
		rebuildLight = light;
		rebuildSeen.take(visible);
		return visible;
	}

	public static boolean lightKnownOff(LightWaitSection section, long chunk) {
		int off = section.afterburner$lightOffAt();
		return off != 0 && off >= allSwitched && chunkSwitched.get(chunk) <= off;
	}

	public static void lightAsked(LightWaitSection section, boolean on) {
		section.afterburner$setLightOffAt(on ? 0 : lightSwitches.get());
	}

	public static ObjectArrayList<SectionRenderDispatcher.RenderSection> withBlockEntities(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible) {
		int now = blockEntityBuilds.get();
		if (now == blockEntityStamp && blockEntitySeen.same(visible)) return WITH_BLOCK_ENTITIES;
		blockEntityStamp = now;
		blockEntitySeen.take(visible);
		WITH_BLOCK_ENTITIES.clear();
		Object[] elements = visible.elements();
		for (int i = 0, n = visible.size(); i < n; i++) {
			SectionRenderDispatcher.RenderSection section = (SectionRenderDispatcher.RenderSection) elements[i];
			if (!section.getCompiled().getRenderableBlockEntities().isEmpty()) WITH_BLOCK_ENTITIES.add(section);
		}
		return WITH_BLOCK_ENTITIES;
	}

	private static final class Seen {
		private Object[] elements = new Object[0];
		private int count = -1;

		boolean same(ObjectArrayList<SectionRenderDispatcher.RenderSection> list) {
			int n = list.size();
			return n == count && Arrays.equals(list.elements(), 0, n, elements, 0, n);
		}

		void take(ObjectArrayList<SectionRenderDispatcher.RenderSection> list) {
			int n = list.size();
			if (elements.length < n) elements = new Object[Math.max(n, elements.length * 2)];
			System.arraycopy(list.elements(), 0, elements, 0, n);
			if (count > n) Arrays.fill(elements, n, count, null);
			count = n;
		}
	}
}

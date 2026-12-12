package com.afterburner.client.render;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Arrays;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

public final class DirtyScan {
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkDirtyScan");
	private static volatile int changes;
	private static int lastChanges = -1, lastCount = -1;
	private static long lastCameraSection = Long.MIN_VALUE;
	private static Object[] lastVisible = new Object[0];
	private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> pending = new ObjectArrayList<>();
	public static long fullScans, shortScans, checks, missed;

	private DirtyScan() {
	}

	public static void changed() {
		changes++;
	}

	public static ObjectArrayList<SectionRenderDispatcher.RenderSection> sections(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible,
			Vec3 camera) {
		int now = changes, n = visible.size();
		long cameraSection = SectionPos.asLong(SectionPos.blockToSectionCoord(camera.x), SectionPos.blockToSectionCoord(camera.y),
				SectionPos.blockToSectionCoord(camera.z));
		if (now == lastChanges && n == lastCount && cameraSection == lastCameraSection && same(visible, n)) {
			int write = 0;
			for (int i = 0, size = pending.size(); i < size; i++) {
				SectionRenderDispatcher.RenderSection section = pending.get(i);
				if (section.isDirty()) pending.set(write++, section);
			}
			pending.size(write);
			shortScans++;
			if (CHECK) check(visible);
			return pending;
		}
		pending.clear();
		if (lastVisible.length < n) lastVisible = new Object[Math.max(1024, Integer.highestOneBit(n) << 1)];
		Object[] copy = lastVisible;
		for (int i = 0; i < n; i++) {
			SectionRenderDispatcher.RenderSection section = visible.get(i);
			copy[i] = section;
			if (section.isDirty()) pending.add(section);
		}
		if (lastCount > n) Arrays.fill(copy, n, Math.min(lastCount, copy.length), null);
		lastCount = n;
		lastChanges = now;
		lastCameraSection = cameraSection;
		fullScans++;
		return pending;
	}

	private static boolean same(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible, int n) {
		Object[] elements = visible.elements(), copy = lastVisible;
		for (int i = 0; i < n; i++) if (elements[i] != copy[i]) return false;
		return true;
	}

	private static void check(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible) {
		checks++;
		for (int i = 0, n = visible.size(); i < n; i++) {
			SectionRenderDispatcher.RenderSection section = visible.get(i);
			if (section.isDirty() && !pending.contains(section)) missed++;
		}
	}

	public static String summary() {
		return String.format("dirty scan: %d full, %d short (%.0f%% skipped)%s", fullScans, shortScans,
				100.0 * shortScans / Math.max(1, fullScans + shortScans), CHECK ? String.format(", checked %d, missed %d", checks, missed) : "");
	}

	static {
		if (CHECK || Boolean.getBoolean("afterburner.dirtyScanStats"))
			Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("[afterburner] " + summary())));
	}
}

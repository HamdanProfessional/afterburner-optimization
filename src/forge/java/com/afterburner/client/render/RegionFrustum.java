package com.afterburner.client.render;

import com.afterburner.client.mixin.render.FrustumAccessor;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.FrustumIntersection;

import java.util.List;

public final class RegionFrustum {
	public static final int OUTSIDE = 0, INSIDE = 1, PARTLY = 2;
	private static final int SLOTS = 64 * 64 * 16;
	private static final long[] keys = new long[SLOTS];
	private static final int[] passes = new int[SLOTS];
	private static final byte[] answers = new byte[SLOTS];
	private static int pass;
	public static long nanos, passCount, fastPasses, walked;
	private static long started;
	private static boolean plain;
	private static FrustumIntersection planes;
	private static double camX, camY, camZ;
	private static volatile int moves;

	private RegionFrustum() {
	}

	public static void moved() {
		moves++;
	}

	public static int moves() {
		return moves;
	}

	public static long key(int x, int y, int z) {
		return ((long) (x >> 7) & 0x3FFFFF) << 42 | ((long) (z >> 7) & 0x3FFFFF) << 20 | ((y >> 6) & 0xFFFFF);
	}

	public static void begin(Frustum frustum) {
		plain = frustum.getClass() == Frustum.class;
		if (!plain) return;
		started = System.nanoTime();
		FrustumAccessor f = (FrustumAccessor) frustum;
		planes = f.afterburner$intersection();
		camX = f.afterburner$camX();
		camY = f.afterburner$camY();
		camZ = f.afterburner$camZ();
		pass++;
	}

	public static void end() {
		if (!plain) return;
		nanos += System.nanoTime() - started;
		passCount++;
	}

	public static boolean pass(RegionList graph, int graphSize, Frustum frustum, List<SectionRenderDispatcher.RenderSection> out) {
		if (!plain || graph.afterburner$count() != graphSize) return false;
		graph.afterburner$refresh();
		fastPasses++;
		walked += graphSize;
		SectionRenderDispatcher.RenderSection[] sections = graph.afterburner$sections();
		long[] regionKeys = graph.afterburner$keys();
		int[] origins = graph.afterburner$origins();
		long lastKey = 0;
		int last = -1;
		for (int i = 0; i < graphSize; i++) {
			long key = regionKeys[i];
			int answer = key == lastKey && last >= 0 ? last : answer(key);
			lastKey = key;
			last = answer;
			if (answer == INSIDE || answer == PARTLY && inView(origins[i * 3], origins[i * 3 + 1], origins[i * 3 + 2])) out.add(sections[i]);
		}
		return true;
	}

	private static boolean inView(int x, int y, int z) {
		float minX = (float) (x - camX), minY = (float) (y - camY), minZ = (float) (z - camZ);
		float maxX = (float) (x + 16 - camX), maxY = (float) (y + 16 - camY), maxZ = (float) (z + 16 - camZ);
		return planes.testAab(minX, minY, minZ, maxX, maxY, maxZ);
	}

	public static int region(AABB box) {
		if (!plain) return PARTLY;
		return answer(key(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ)));
	}

	private static int answer(long key) {
		int rx = (int) (key >> 42), rz = (int) (key << 22 >> 42), ry = (int) (key << 44 >> 44);
		int slot = ((rx & 63) << 10 | (rz & 63) << 4) | (ry & 15);
		if (passes[slot] == pass && keys[slot] == key) return answers[slot];
		double x = (double) rx * 128, y = (double) ry * 64, z = (double) rz * 128;
		int r = planes.intersectAab((float) (x - camX), (float) (y - camY), (float) (z - camZ),
				(float) (x + 128 - camX), (float) (y + 64 - camY), (float) (z + 128 - camZ));
		int answer = r == FrustumIntersection.INSIDE ? INSIDE : r == FrustumIntersection.INTERSECT ? PARTLY : OUTSIDE;
		passes[slot] = pass;
		keys[slot] = key;
		answers[slot] = (byte) answer;
		return answer;
	}
}

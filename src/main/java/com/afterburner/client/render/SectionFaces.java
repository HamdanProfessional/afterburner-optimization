package com.afterburner.client.render;

import net.minecraft.client.renderer.DynamicGpuData;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.List;

public final class SectionFaces {
	private static final int WEST = 0, EAST = 1, DOWN = 2, UP = 3, NORTH = 4, SOUTH = 5, PP = 6, NN = 7, PN = 8, NP = 9, ANY = 10, GROUPS = 11;
	private static final int[] DIAGONAL_X = {1, -1, 1, -1}, DIAGONAL_Z = {1, -1, -1, 1};
	private static final float FLAT = 1.0E-4F, DIAGONAL_FLAT = 1.0E-3F;
	private static final float MARGIN = 0.125F;
	private static final float DIAGONAL_MARGIN = 0.1875F;
	private static final int MIN_GAP = 16;
	private static final boolean DIAGONALS = !"false".equals(System.getProperty("afterburner.diagonalFaces"));

	public static long drawnQuads, totalQuads;

	private static final int ORDER = 0, START = GROUPS, PLANE = 2 * GROUPS + 1;
	public static final int SIZE = 3 * GROUPS + 1;
	private final int[] data = new int[SIZE];

	private SectionFaces(int[] order) {
		System.arraycopy(order, 0, data, ORDER, GROUPS);
	}

	private static final ThreadLocal<byte[][]> SCRATCH = ThreadLocal.withInitial(() -> new byte[][] {new byte[0], new byte[0]});

	private static byte[] scratch(int which, int size) {
		byte[][] held = SCRATCH.get();
		if (held[which].length < size) held[which] = new byte[Math.max(size, held[which].length + (held[which].length >> 1))];
		return held[which];
	}

	public static @Nullable SectionFaces sort(ByteBuffer vertices, int vertexCount, int vertexSize, int cx, int cy, int cz, int @Nullable [] moved) {
		if (vertexCount % 4 != 0 || vertexCount < 8) return null;
		int quads = vertexCount / 4, quadSize = vertexSize * 4;
		SectionFaces faces = new SectionFaces(order(cx, cy, cz));
		int[] data = faces.data;
		float[] plane = new float[GROUPS];
		for (int g = 0; g < GROUPS; g++) plane[g] = isPositive(g) ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
		byte[] groupOf = scratch(0, quads);
		int[] count = new int[GROUPS];
		for (int q = 0; q < quads; q++) {
			int g = classify(vertices, q * quadSize, vertexSize, plane);
			groupOf[q] = (byte) g;
			count[g]++;
		}
		if (count[ANY] == quads) return null;
		for (int g = 0; g < GROUPS; g++) data[PLANE + g] = Float.floatToRawIntBits(plane[g]);

		int[] next = new int[GROUPS];
		for (int pos = 0; pos < GROUPS; pos++) {
			int g = data[ORDER + pos];
			next[g] = data[START + pos];
			data[START + pos + 1] = data[START + pos] + count[g];
		}
		byte[] copy = scratch(1, quads * quadSize);
		vertices.get(0, copy, 0, quads * quadSize);
		for (int q = 0; q < quads; q++) {
			int to = next[groupOf[q]]++;
			if (moved != null) moved[q] = to;
			vertices.put(to * quadSize, copy, q * quadSize, quadSize);
		}
		return faces;
	}

	private static int[] order(int cx, int cy, int cz) {
		int[] order = new int[GROUPS];
		int[] side = {cx, cy, cz};
		int[] facing = new int[GROUPS];
		for (int axis = 0; axis < 3; axis++) {
			facing[axis * 2] = -side[axis];
			facing[axis * 2 + 1] = side[axis];
		}
		for (int d = 0; d < 4; d++) {
			int x = DIAGONAL_X[d] * cx, z = DIAGONAL_Z[d] * cz;
			facing[PP + d] = x > 0 && z > 0 ? 1 : x < 0 && z < 0 ? -1 : 0;
		}
		int at = 0;
		for (int want : new int[] {-1, 0}) {
			for (int g = 0; g < ANY; g++) {
				if (facing[g] == want) order[at++] = g;
			}
		}
		order[at++] = ANY;
		for (int g = 0; g < ANY; g++) {
			if (facing[g] == 1) order[at++] = g;
		}
		return order;
	}

	private static int classify(ByteBuffer v, int at, int stride, float[] plane) {
		float x0 = v.getFloat(at), y0 = v.getFloat(at + 4), z0 = v.getFloat(at + 8);
		float x1 = v.getFloat(at + stride), y1 = v.getFloat(at + stride + 4), z1 = v.getFloat(at + stride + 8);
		float x2 = v.getFloat(at + 2 * stride), y2 = v.getFloat(at + 2 * stride + 4), z2 = v.getFloat(at + 2 * stride + 8);
		float x3 = v.getFloat(at + 3 * stride), y3 = v.getFloat(at + 3 * stride + 4), z3 = v.getFloat(at + 3 * stride + 8);
		float nx = (y1 - y0) * (z2 - z0) - (z1 - z0) * (y2 - y0);
		float ny = (z1 - z0) * (x2 - x0) - (x1 - x0) * (z2 - z0);
		float nz = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0);
		if (nx == 0 && ny == 0 && nz == 0) {
			nx = (y2 - y0) * (z3 - z0) - (z2 - z0) * (y3 - y0);
			ny = (z2 - z0) * (x3 - x0) - (x2 - x0) * (z3 - z0);
			nz = (x2 - x0) * (y3 - y0) - (y2 - y0) * (x3 - x0);
		}
		int g;
		float p;
		if (same(x0, x1, x2, x3) && nx != 0) {
			g = nx > 0 ? EAST : WEST;
			p = x0;
		} else if (same(y0, y1, y2, y3) && ny != 0) {
			g = ny > 0 ? UP : DOWN;
			p = y0;
		} else if (same(z0, z1, z2, z3) && nz != 0) {
			g = nz > 0 ? SOUTH : NORTH;
			p = z0;
		} else {
			return diagonal(nx, ny, nz, x0, z0, x1, z1, x2, z2, x3, z3, plane);
		}
		plane[g] = isPositive(g) ? Math.min(plane[g], p) : Math.max(plane[g], p);
		return g;
	}

	private static int diagonal(float nx, float ny, float nz, float x0, float z0, float x1, float z1, float x2, float z2, float x3, float z3,
			float[] plane) {
		float ax = Math.abs(nx), az = Math.abs(nz), length = ax + Math.abs(ny) + az;
		if (!DIAGONALS || ax == 0 || az == 0 || Math.abs(ny) > 1.0E-3F * length || Math.abs(ax - az) > 1.0E-3F * length) return ANY;
		int sx = nx > 0 ? 1 : -1, sz = nz > 0 ? 1 : -1;
		float p = sx * x0 + sz * z0;
		if (Math.abs(sx * x1 + sz * z1 - p) > DIAGONAL_FLAT || Math.abs(sx * x2 + sz * z2 - p) > DIAGONAL_FLAT
				|| Math.abs(sx * x3 + sz * z3 - p) > DIAGONAL_FLAT) return ANY;
		int g = sx > 0 ? (sz > 0 ? PP : PN) : (sz > 0 ? NP : NN);
		plane[g] = Math.min(plane[g], p);
		return g;
	}

	private static boolean same(float a, float b, float c, float d) {
		return Math.abs(a - b) < FLAT && Math.abs(a - c) < FLAT && Math.abs(a - d) < FLAT;
	}

	private static boolean isPositive(int g) {
		return g == EAST || g == UP || g == SOUTH || g >= PP;
	}

	private static boolean visible(int[] data, int at, int g, double x, double y, double z) {
		if (g == ANY) return true;
		float plane = Float.intBitsToFloat(data[at + PLANE + g]);
		return switch (g) {
			case WEST -> x < plane + MARGIN;
			case EAST -> x > plane - MARGIN;
			case DOWN -> y < plane + MARGIN;
			case UP -> y > plane - MARGIN;
			case NORTH -> z < plane + MARGIN;
			case SOUTH -> z > plane - MARGIN;
			default -> DIAGONAL_X[g - PP] * x + DIAGONAL_Z[g - PP] * z > plane - DIAGONAL_MARGIN;
		};
	}

	public boolean matches(int indexCount) {
		return indexCount == data[START + GROUPS] * 6;
	}

	public void copyTo(int[] dst, int at) {
		System.arraycopy(data, 0, dst, at, SIZE);
	}

	public boolean addVisible(List<Object> draws, DynamicGpuData.IndexedDraw whole, double x, double y, double z, boolean split) {
		int quads = data[START + GROUPS];
		if (whole.indexCount() != quads * 6 || whole.firstIndex() != 0) return false;
		int runStart = 0, runEnd = -1, drawn = 0;
		for (int pos = 0; pos < GROUPS; pos++) {
			int s = data[START + pos], e = data[START + pos + 1];
			if (s == e || !visible(data, 0, data[ORDER + pos], x, y, z)) continue;
			if (runEnd < 0) {
				runStart = s;
			} else if (split && s != runEnd) {
				drawn += add(draws, whole, runStart, runEnd);
				runStart = s;
			}
			runEnd = e;
		}
		drawn += add(draws, whole, runStart, runEnd);
		drawnQuads += drawn;
		totalQuads += quads;
		return true;
	}

	public interface Sink {
		void add(long indexOffset, int indexCount, int baseVertex);
	}

	public static void addVisible(Sink sink, int[] data, int at, int baseVertex, double x, double y, double z) {
		int quads = data[at + START + GROUPS];
		int runStart = 0, runEnd = -1, drawn = 0;
		for (int pos = 0; pos < GROUPS; pos++) {
			int s = data[at + START + pos], e = data[at + START + pos + 1];
			if (s == e || !visible(data, at, data[at + ORDER + pos], x, y, z)) continue;
			if (runEnd < 0) {
				runStart = s;
			} else if (s - runEnd >= MIN_GAP) {
				sink.add(0, (runEnd - runStart) * 6, baseVertex + runStart * 4);
				drawn += runEnd - runStart;
				runStart = s;
			}
			runEnd = e;
		}
		if (runEnd > runStart) {
			sink.add(0, (runEnd - runStart) * 6, baseVertex + runStart * 4);
			drawn += runEnd - runStart;
		}
		drawnQuads += drawn;
		totalQuads += quads;
	}

	public static boolean holds(int[] data, int at, double x, double y, double z, float[] box, int b) {
		for (int k = 0; k < 10; k += 2) {
			box[b + k] = Float.NEGATIVE_INFINITY;
			box[b + k + 1] = Float.POSITIVE_INFINITY;
		}
		double u = x + z, v = x - z;
		boolean any = false;
		for (int pos = 0; pos < GROUPS; pos++) {
			if (data[at + START + pos] == data[at + START + pos + 1]) continue;
			int g = data[at + ORDER + pos];
			if (g == ANY) continue;
			any = true;
			float plane = Float.intBitsToFloat(data[at + PLANE + g]);
			switch (g) {
				case WEST -> keep(box, b, x, plane + MARGIN);
				case EAST -> keep(box, b, x, plane - MARGIN);
				case DOWN -> keep(box, b + 2, y, plane + MARGIN);
				case UP -> keep(box, b + 2, y, plane - MARGIN);
				case NORTH -> keep(box, b + 4, z, plane + MARGIN);
				case SOUTH -> keep(box, b + 4, z, plane - MARGIN);
				case PP -> keep(box, b + 6, u, plane - DIAGONAL_MARGIN);
				case NN -> keep(box, b + 6, u, -(plane - DIAGONAL_MARGIN));
				case PN -> keep(box, b + 8, v, plane - DIAGONAL_MARGIN);
				default -> keep(box, b + 8, v, -(plane - DIAGONAL_MARGIN));
			}
		}
		return any;
	}

	static void keep(float[] box, int k, double c, float threshold) {
		if (c < threshold) {
			box[k + 1] = Math.min(box[k + 1], threshold);
		} else if (c > threshold) {
			box[k] = Math.max(box[k], threshold);
		} else {
			box[k] = box[k + 1] = threshold;
		}
	}

	private static int add(List<Object> draws, DynamicGpuData.IndexedDraw whole, int from, int to) {
		if (to <= from) return 0;
		draws.add(new DynamicGpuData.IndexedDraw((to - from) * 6, whole.instanceCount(), 0, whole.baseVertex() + from * 4, whole.baseInstance()));
		return to - from;
	}
}

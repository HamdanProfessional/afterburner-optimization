package com.afterburner.client.render;

import java.lang.ref.WeakReference;
import net.minecraft.util.Mth;

public final class ShadowCells {
	public static int blockEpoch;

	private static final int SLOTS = 512;
	private static final ShadowCells[] TABLE = new ShadowCells[SLOTS];

	private WeakReference<Object> level;
	private int lightEpoch, blocks, sky, x0, x1, z0, z1, yLo, y1;
	private int[] colStart = new int[16];
	private int[] ys = new int[16];
	private byte[] bright = new byte[16];
	private Object[] shapes = new Object[16];
	private int cells, columns;
	private final float[] curve = new float[16];

	public interface Sink {
		void piece(float relativeX, float relativeY, float relativeZ, Object shape, float alpha);
	}

	public interface Curve {
		float at(int lightLevel);
	}

	private ShadowCells() {
	}

	public static ShadowCells slot(int x0, int x1, int z0, int z1, int y1) {
		int h = x0 * 0x9E3779B1 ^ z0 * 0x85EBCA6B ^ y1 * 0xC2B2AE35 ^ (x1 - x0) * 31 ^ (z1 - z0) * 131;
		h ^= h >>> 15;
		int i = h & (SLOTS - 1);
		ShadowCells c = TABLE[i];
		if (c == null) TABLE[i] = c = new ShadowCells();
		return c;
	}

	public static void clear() {
		java.util.Arrays.fill(TABLE, null);
	}

	public boolean valid(Object level, int lightEpoch, int sky, int x0, int x1, int z0, int z1, int y0, int y1) {
		return this.level != null && this.level.get() == level && this.lightEpoch == lightEpoch && this.blocks == blockEpoch && this.sky == sky
				&& this.x0 == x0 && this.x1 == x1 && this.z0 == z0 && this.z1 == z1 && this.y1 == y1 && y0 >= this.yLo;
	}

	public void begin(Object level, int lightEpoch, int sky, int x0, int x1, int z0, int z1, int yLo, int y1, Curve curve) {
		this.level = new WeakReference<>(level);
		this.lightEpoch = lightEpoch;
		this.blocks = blockEpoch;
		this.sky = sky;
		this.x0 = x0;
		this.x1 = x1;
		this.z0 = z0;
		this.z1 = z1;
		this.yLo = yLo;
		this.y1 = y1;
		cells = 0;
		columns = 0;
		int cols = (x1 - x0 + 1) * (z1 - z0 + 1);
		if (colStart.length < cols + 1) colStart = new int[cols + 1];
		colStart[0] = 0;
		for (int i = 0; i < 16; i++) this.curve[i] = curve.at(i);
	}

	public void add(int y, int brightness, Object shape) {
		if (cells == ys.length) {
			int n = cells * 2;
			ys = java.util.Arrays.copyOf(ys, n);
			bright = java.util.Arrays.copyOf(bright, n);
			shapes = java.util.Arrays.copyOf(shapes, n);
		}
		ys[cells] = y;
		bright[cells] = (byte) brightness;
		shapes[cells] = shape;
		cells++;
	}

	public void endColumn() {
		colStart[++columns] = cells;
	}

	public int cells() {
		return cells;
	}

	public void emit(double sx, double sy, double sz, float pow, int y0, Sink sink) {
		int col = 0;
		for (int z = z0; z <= z1; z++) {
			for (int x = x0; x <= x1; x++, col++) {
				for (int i = colStart[col], end = colStart[col + 1]; i < end; i++) {
					int y = ys[i];
					if (y < y0) continue;
					float powerAtDepth = pow - (float) (sy - y) * 0.5F;
					float alpha = Mth.clamp(powerAtDepth * 0.5F * curve[bright[i]], 0.0F, 1.0F);
					sink.piece((float) (x - sx), (float) (y - sy), (float) (z - sz), shapes[i], alpha);
				}
			}
		}
	}
}

package com.afterburner.client.texture;

import org.jspecify.annotations.Nullable;

public final class AlphaMask {
	@FunctionalInterface
	public interface Alpha {
		int at(int x, int y);
	}

	public static final int CLEAR = 1, SOFT = 2;

	private final int width, height;
	private final long @Nullable [] clear;
	private final long @Nullable [] soft;

	private AlphaMask(int width, int height, long @Nullable [] clear, long @Nullable [] soft) {
		this.width = width;
		this.height = height;
		this.clear = clear;
		this.soft = soft;
	}

	public static AlphaMask of(int width, int height, boolean anyClear, boolean anySoft, Alpha alpha) {
		int words = (int) (((long) width * height + 63) >>> 6);
		long[] clear = anyClear ? new long[words] : null;
		long[] soft = anySoft ? new long[words] : null;
		if (clear != null || soft != null) {
			for (int y = 0; y < height; y++) {
				int row = y * width;
				for (int x = 0; x < width; x++) {
					int a = alpha.at(x, y);
					if (a == 0) {
						if (clear != null) clear[(row + x) >>> 6] |= 1L << (row + x);
					} else if (a != 255 && soft != null) {
						soft[(row + x) >>> 6] |= 1L << (row + x);
					}
				}
			}
		}
		return new AlphaMask(width, height, clear, soft);
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	public boolean isClear(int x, int y) {
		if (x < 0 || y < 0 || x >= width || y >= height) throw new IllegalArgumentException("pixel " + x + "," + y + " is outside the " + width + "x" + height + " picture");
		return clear != null && bit(clear, y * width + x);
	}

	public int holds(int x0, int y0, int x1, int y1) {
		if (x0 < 0 || y0 < 0 || x1 > width || y1 > height) {
			throw new IllegalArgumentException("Cannot compute translucency out of bounds: [" + x0 + ", " + y0 + ", " + x1 + ", " + y1 + "] in " + width + "x" + height + " image");
		}
		int found = 0;
		for (int y = y0; y < y1 && found != (CLEAR | SOFT); y++) {
			int from = y * width + x0, to = y * width + x1;
			if ((found & CLEAR) == 0 && clear != null && any(clear, from, to)) found |= CLEAR;
			if ((found & SOFT) == 0 && soft != null && any(soft, from, to)) found |= SOFT;
		}
		return found;
	}

	public long bytes() {
		return (clear == null ? 0 : clear.length * 8L) + (soft == null ? 0 : soft.length * 8L);
	}

	private static boolean bit(long[] bits, int i) {
		return (bits[i >>> 6] & 1L << i) != 0;
	}

	private static boolean any(long[] bits, int from, int to) {
		if (from >= to) return false;
		int first = from >>> 6, last = (to - 1) >>> 6;
		long head = -1L << from;
		long tail = -1L >>> -to;
		if (first == last) return (bits[first] & head & tail) != 0;
		if ((bits[first] & head) != 0) return true;
		for (int w = first + 1; w < last; w++) if (bits[w] != 0) return true;
		return (bits[last] & tail) != 0;
	}
}

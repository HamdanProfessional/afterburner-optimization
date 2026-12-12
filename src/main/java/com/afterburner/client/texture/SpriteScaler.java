package com.afterburner.client.texture;

public final class SpriteScaler {
	public static final int MIN_SIDE = 16;

	private static final float[] TO_LINEAR = new float[256];
	private static final int STEPS = 1 << 14;
	private static final byte[] TO_SRGB = new byte[STEPS + 1];

	static {
		for (int i = 0; i < 256; i++) {
			double c = i / 255.0;
			TO_LINEAR[i] = (float) (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
		}
		for (int i = 0; i <= STEPS; i++) {
			double l = i / (double) STEPS;
			double c = l <= 0.0031308 ? l * 12.92 : 1.055 * Math.pow(l, 1 / 2.4) - 0.055;
			TO_SRGB[i] = (byte) Math.max(0, Math.min(255, Math.round(c * 255.0)));
		}
	}

	private SpriteScaler() {
	}

	public static int divisor(int frameWidth, int frameHeight, int cap) {
		if (cap <= 0) return 1;
		cap = Math.max(cap, MIN_SIDE);
		int longer = Math.max(frameWidth, frameHeight);
		int d = 1;
		while (ceilDiv(longer, d) > cap) d *= 2;
		return d;
	}

	public static int[] sizeFor(int frameWidth, int frameHeight, int cap) {
		int longer = Math.max(frameWidth, frameHeight);
		if (cap <= 0 || longer <= Math.max(cap, MIN_SIDE)) return new int[] {frameWidth, frameHeight};
		cap = Math.max(cap, MIN_SIDE);
		if (Integer.bitCount(cap) == 1) {
			int d = divisor(frameWidth, frameHeight, cap);
			return new int[] {scaledSide(frameWidth, d), scaledSide(frameHeight, d)};
		}
		return new int[] {freeSide(frameWidth, cap, longer), freeSide(frameHeight, cap, longer)};
	}

	private static int freeSide(int side, int cap, int longer) {
		double v = side * (double) cap / longer;
		int r = v >= MIN_SIDE ? (int) Math.round(v / 16.0) * 16 : Math.max(1, (int) Math.round(v));
		return Math.max(1, Math.min(side, r));
	}

	public static int scaledSide(int side, int divisor) {
		return Math.max(1, ceilDiv(side, divisor));
	}

	private static int ceilDiv(int a, int b) {
		return (a + b - 1) / b;
	}

	public static int[] scale(int[] argb, int w, int h, int fw, int fh, int tw, int th) {
		if (w % fw != 0 || h % fh != 0) throw new IllegalArgumentException(w + "x" + h + " is not a whole number of " + fw + "x" + fh + " frames");
		if (tw > fw || th > fh || tw < 1 || th < 1) throw new IllegalArgumentException("can only scale down: " + fw + "x" + fh + " to " + tw + "x" + th);
		int cols = w / fw, rows = h / fh;
		int nw = cols * tw, nh = rows * th;
		boolean hard = !anySoft(argb);
		if (cols == 1 && rows == 1) return scaleFrame(argb, fw, fh, tw, th, hard);
		int[] out = new int[nw * nh];
		Span xs = new Span(fw, tw), ys = new Span(fh, th);
		for (int fy = 0; fy < rows; fy++) {
			for (int fx = 0; fx < cols; fx++) {
				int ox = fx * fw, oy = fy * fh, nx = fx * tw, ny = fy * th;
				for (int y = 0; y < th; y++) {
					for (int x = 0; x < tw; x++) {
						out[(ny + y) * nw + nx + x] = average(argb, w, ox, oy, xs, x, ys, y, hard);
					}
				}
			}
		}
		return out;
	}

	public static int[] scaleFrame(int[] argb, int fw, int fh, int tw, int th, boolean hard) {
		if (argb.length != fw * fh) throw new IllegalArgumentException("not one frame");
		int[] out = new int[tw * th];
		Span xs = new Span(fw, tw), ys = new Span(fh, th);
		for (int y = 0; y < th; y++) {
			for (int x = 0; x < tw; x++) out[y * tw + x] = average(argb, fw, 0, 0, xs, x, ys, y, hard);
		}
		return out;
	}

	public static boolean anySoft(int[] argb) {
		for (int p : argb) {
			int a = p >>> 24;
			if (a != 0 && a != 255) return true;
		}
		return false;
	}

	private static int average(int[] argb, int w, int ox, int oy, Span xs, int x, Span ys, int y, boolean hard) {
		float a = 0, r = 0, g = 0, b = 0, area = 0;
		float[] wys = ys.weights[y], wxs = xs.weights[x];
		for (int j = ys.first[y]; j <= ys.last[y]; j++) {
			float wy = wys[j - ys.first[y]];
			int row = (oy + j) * w + ox;
			for (int i = xs.first[x]; i <= xs.last[x]; i++) {
				float wt = wy * wxs[i - xs.first[x]];
				int p = argb[row + i];
				int pa = p >>> 24;
				area += wt;
				if (pa == 0) continue;
				float wa = wt * pa;
				a += wa;
				r += wa * TO_LINEAR[p >> 16 & 255];
				g += wa * TO_LINEAR[p >> 8 & 255];
				b += wa * TO_LINEAR[p & 255];
			}
		}
		if (a <= 0) return 0;
		int alpha;
		if (hard) {
			alpha = a * (1.0f / 255.0f) >= area * 0.5f ? 255 : 0;
			if (alpha == 0) return 0;
		} else {
			alpha = Math.min(255, Math.round(a / area));
			if (alpha == 0) return 0;
		}
		return alpha << 24 | encode(r / a) << 16 | encode(g / a) << 8 | encode(b / a);
	}

	private static int encode(float linear) {
		int i = (int) (linear * STEPS + 0.5f);
		return TO_SRGB[i < 0 ? 0 : Math.min(i, STEPS)] & 255;
	}

	private static final class Span {
		final int[] first, last;
		final float[][] weights;

		Span(int from, int to) {
			first = new int[to];
			last = new int[to];
			weights = new float[to][];
			for (int i = 0; i < to; i++) {
				long lo = (long) i * from, hi = (long) (i + 1) * from;
				first[i] = (int) (lo / to);
				last[i] = (int) ((hi - 1) / to);
				weights[i] = new float[last[i] - first[i] + 1];
				for (int j = first[i]; j <= last[i]; j++) {
					long a = Math.max((long) j * to, lo), b = Math.min((long) (j + 1) * to, hi);
					weights[i][j - first[i]] = b <= a ? 0 : (b - a) / (float) to;
				}
			}
		}
	}

	static float totalWeight(int from, int to, int i) {
		float t = 0;
		for (float w : new Span(from, to).weights[i]) t += w;
		return t;
	}
}

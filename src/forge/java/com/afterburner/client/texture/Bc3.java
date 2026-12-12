package com.afterburner.client.texture;

public final class Bc3 {
	private Bc3() {
	}

	public static int levelBytes(int w, int h) {
		return ((w + 3) >> 2) * ((h + 3) >> 2) * 16;
	}

	public static void encodeRows(int[] src, int w, int h, int by0, int by1, byte[] out) {
		int bw = (w + 3) >> 2;
		int[] px = new int[16];
		int[] idx = new int[16];
		int[] alphaIdx = new int[16];
		int[] alphaIdx2 = new int[16];
		int[] pal = new int[12];
		int[] alphaPal = new int[8];
		for (int by = by0; by < by1; by++) {
			for (int bx = 0; bx < bw; bx++) {
				boolean same = true;
				int first = 0;
				for (int j = 0; j < 4; j++) {
					int y = Math.min(h - 1, by * 4 + j);
					int base = y * w;
					for (int i = 0; i < 4; i++) {
						int p = src[base + Math.min(w - 1, bx * 4 + i)];
						px[j * 4 + i] = p;
						if (j == 0 && i == 0) first = p;
						else if (p != first) same = false;
					}
				}
				int o = ((by - by0) * bw + bx) * 16;
				if (same && (first >>> 24) == 255) {
					solid(first, out, o);
				} else {
					encodeAlpha(px, out, o, alphaPal, alphaIdx, alphaIdx2);
					encodeColor(px, out, o + 8, pal, idx);
				}
			}
		}
	}

	public static byte[] encode(int[] src, int w, int h) {
		byte[] out = new byte[levelBytes(w, h)];
		encodeRows(src, w, h, 0, (h + 3) >> 2, out);
		return out;
	}

	private static final int[] EXP5 = new int[32], EXP6 = new int[64];

	static {
		for (int i = 0; i < 32; i++) EXP5[i] = (i << 3) | (i >> 2);
		for (int i = 0; i < 64; i++) EXP6[i] = (i << 2) | (i >> 4);
	}

	private static void solid(int argb, byte[] out, int o) {
		out[o] = (byte) 255;
		out[o + 1] = (byte) 255;
		for (int k = 2; k < 8; k++) out[o + k] = 0;
		int c = (nearest(EXP5, 32, (argb >> 16) & 255) << 11) | (nearest(EXP6, 64, (argb >> 8) & 255) << 5) | nearest(EXP5, 32, argb & 255);
		out[o + 8] = (byte) c;
		out[o + 9] = (byte) (c >> 8);
		out[o + 10] = (byte) c;
		out[o + 11] = (byte) (c >> 8);
		out[o + 12] = out[o + 13] = out[o + 14] = out[o + 15] = 0;
	}

	private static int nearest(int[] expanded, int n, int v) {
		int best = 0, bestDist = 1 << 30;
		for (int i = 0; i < n; i++) {
			int d = Math.abs(expanded[i] - v);
			if (d < bestDist) {
				bestDist = d;
				best = i;
			}
		}
		return best;
	}

	private static void encodeAlpha(int[] px, byte[] out, int o, int[] p, int[] idx8, int[] idx6) {
		int amin = 255, amax = 0;
		for (int i = 0; i < 16; i++) {
			int a = px[i] >>> 24;
			if (a < amin) amin = a;
			if (a > amax) amax = a;
		}
		if (amin == amax) {
			out[o] = (byte) amax;
			out[o + 1] = (byte) amax;
			for (int k = 2; k < 8; k++) out[o + k] = 0;
			return;
		}
		p[0] = amax;
		p[1] = amin;
		for (int k = 2; k < 8; k++) p[k] = ((8 - k) * amax + (k - 1) * amin) / 7;
		int err8 = assignAlpha(px, p, idx8);
		int end0 = amax, end1 = amin;
		int[] best = idx8;
		if ((amin == 0 || amax == 255) && err8 > 0) {
			int lo = 255, hi = 0;
			for (int i = 0; i < 16; i++) {
				int a = px[i] >>> 24;
				if (a != 0 && a != 255) {
					if (a < lo) lo = a;
					if (a > hi) hi = a;
				}
			}
			if (lo > hi) {
				lo = 128;
				hi = 128;
			}
			p[0] = lo;
			p[1] = hi;
			for (int k = 2; k < 6; k++) p[k] = ((6 - k) * lo + (k - 1) * hi) / 5;
			p[6] = 0;
			p[7] = 255;
			if (assignAlpha(px, p, idx6) < err8) {
				end0 = lo;
				end1 = hi;
				best = idx6;
			}
		}
		out[o] = (byte) end0;
		out[o + 1] = (byte) end1;
		long bits = 0;
		for (int i = 0; i < 16; i++) bits |= (long) best[i] << (3 * i);
		for (int k = 0; k < 6; k++) out[o + 2 + k] = (byte) (bits >> (8 * k));
	}

	private static int assignAlpha(int[] px, int[] p, int[] idx) {
		int err = 0;
		for (int i = 0; i < 16; i++) {
			int a = px[i] >>> 24;
			int bestDist = 1 << 30, bestK = 0;
			for (int k = 0; k < 8; k++) {
				int d = a - p[k];
				d *= d;
				if (d < bestDist) {
					bestDist = d;
					bestK = k;
				}
			}
			idx[i] = bestK;
			err += bestDist;
		}
		return err;
	}

	private static final int[] ORDER = {0, 2, 3, 1};

	private static void encodeColor(int[] px, byte[] out, int o, int[] pal, int[] idx) {
		float sr = 0, sg = 0, sb = 0;
		int n = 0;
		for (int i = 0; i < 16; i++) {
			int p = px[i];
			if ((p >>> 24) == 0) continue;
			sr += (p >> 16) & 255;
			sg += (p >> 8) & 255;
			sb += p & 255;
			n++;
		}
		if (n == 0) {
			for (int k = 0; k < 8; k++) out[o + k] = 0;
			return;
		}
		float mr = sr / n, mg = sg / n, mb = sb / n;
		float xx = 0, xy = 0, xz = 0, yy = 0, yz = 0, zz = 0;
		for (int i = 0; i < 16; i++) {
			int p = px[i];
			if ((p >>> 24) == 0) continue;
			float r = ((p >> 16) & 255) - mr, g = ((p >> 8) & 255) - mg, b = (p & 255) - mb;
			xx += r * r;
			xy += r * g;
			xz += r * b;
			yy += g * g;
			yz += g * b;
			zz += b * b;
		}
		float vr = 1, vg = 1, vb = 1;
		for (int it = 0; it < 4; it++) {
			float nr = xx * vr + xy * vg + xz * vb;
			float ng = xy * vr + yy * vg + yz * vb;
			float nb = xz * vr + yz * vg + zz * vb;
			float m = Math.max(Math.abs(nr), Math.max(Math.abs(ng), Math.abs(nb)));
			if (m < 1e-6f) {
				vr = vg = vb = 0;
				break;
			}
			float inv = 1f / m;
			vr = nr * inv;
			vg = ng * inv;
			vb = nb * inv;
		}
		float tmin = 0, tmax = 0;
		if (vr != 0 || vg != 0 || vb != 0) {
			tmin = Float.MAX_VALUE;
			tmax = -Float.MAX_VALUE;
			for (int i = 0; i < 16; i++) {
				int p = px[i];
				if ((p >>> 24) == 0) continue;
				float t = (((p >> 16) & 255) - mr) * vr + (((p >> 8) & 255) - mg) * vg + ((p & 255) - mb) * vb;
				if (t < tmin) tmin = t;
				if (t > tmax) tmax = t;
			}
			float norm = vr * vr + vg * vg + vb * vb;
			tmin /= norm;
			tmax /= norm;
		}
		int c0 = pack(mr + vr * tmax, mg + vg * tmax, mb + vb * tmax);
		int c1 = pack(mr + vr * tmin, mg + vg * tmin, mb + vb * tmin);
		palette(c0, c1, pal);
		int dr = pal[3] - pal[0], dg = pal[4] - pal[1], db = pal[5] - pal[2];
		int dd = dr * dr + dg * dg + db * db;
		if (dd == 0) {
			java.util.Arrays.fill(idx, 0);
		} else {
			float inv = 3f / dd;
			for (int i = 0; i < 16; i++) {
				int p = px[i];
				float s = (((p >> 16) & 255) - pal[0]) * dr + (((p >> 8) & 255) - pal[1]) * dg + ((p & 255) - pal[2]) * db;
				int k = (int) (s * inv + 0.5f);
				idx[i] = ORDER[k < 0 ? 0 : Math.min(k, 3)];
			}
		}
		out[o] = (byte) c0;
		out[o + 1] = (byte) (c0 >> 8);
		out[o + 2] = (byte) c1;
		out[o + 3] = (byte) (c1 >> 8);
		int bits = 0;
		for (int i = 0; i < 16; i++) bits |= idx[i] << (2 * i);
		out[o + 4] = (byte) bits;
		out[o + 5] = (byte) (bits >> 8);
		out[o + 6] = (byte) (bits >> 16);
		out[o + 7] = (byte) (bits >> 24);
	}

	private static int pack(float r, float g, float b) {
		int r5 = clamp((int) (r * (31f / 255f) + 0.5f), 31);
		int g6 = clamp((int) (g * (63f / 255f) + 0.5f), 63);
		int b5 = clamp((int) (b * (31f / 255f) + 0.5f), 31);
		return (r5 << 11) | (g6 << 5) | b5;
	}

	private static int clamp(int v, int max) {
		return v < 0 ? 0 : Math.min(v, max);
	}

	private static void palette(int c0, int c1, int[] pal) {
		int r0 = EXP5[c0 >> 11], g0 = EXP6[(c0 >> 5) & 63], b0 = EXP5[c0 & 31];
		int r1 = EXP5[c1 >> 11], g1 = EXP6[(c1 >> 5) & 63], b1 = EXP5[c1 & 31];
		pal[0] = r0;
		pal[1] = g0;
		pal[2] = b0;
		pal[3] = r1;
		pal[4] = g1;
		pal[5] = b1;
		pal[6] = (2 * r0 + r1) / 3;
		pal[7] = (2 * g0 + g1) / 3;
		pal[8] = (2 * b0 + b1) / 3;
		pal[9] = (r0 + 2 * r1) / 3;
		pal[10] = (g0 + 2 * g1) / 3;
		pal[11] = (b0 + 2 * b1) / 3;
	}

	public static void decode(byte[] in, int w, int h, int[] dst) {
		int bw = (w + 3) >> 2, bh = (h + 3) >> 2;
		int[] pal = new int[12];
		int[] ap = new int[8];
		for (int by = 0; by < bh; by++) {
			for (int bx = 0; bx < bw; bx++) {
				int o = (by * bw + bx) * 16;
				int a0 = in[o] & 255, a1 = in[o + 1] & 255;
				ap[0] = a0;
				ap[1] = a1;
				if (a0 > a1) {
					for (int k = 2; k < 8; k++) ap[k] = ((8 - k) * a0 + (k - 1) * a1) / 7;
				} else {
					for (int k = 2; k < 6; k++) ap[k] = ((6 - k) * a0 + (k - 1) * a1) / 5;
					ap[6] = 0;
					ap[7] = 255;
				}
				long alphaBits = 0;
				for (int k = 0; k < 6; k++) alphaBits |= (long) (in[o + 2 + k] & 255) << (8 * k);
				palette((in[o + 8] & 255) | ((in[o + 9] & 255) << 8), (in[o + 10] & 255) | ((in[o + 11] & 255) << 8), pal);
				int bits = (in[o + 12] & 255) | ((in[o + 13] & 255) << 8) | ((in[o + 14] & 255) << 16) | ((in[o + 15] & 255) << 24);
				for (int j = 0; j < 4; j++) {
					for (int i = 0; i < 4; i++) {
						int x = bx * 4 + i, y = by * 4 + j;
						if (x >= w || y >= h) continue;
						int n = j * 4 + i;
						int a = ap[(int) ((alphaBits >> (3 * n)) & 7)];
						int c = (bits >> (2 * n)) & 3;
						dst[y * w + x] = (a << 24) | (pal[c * 3] << 16) | (pal[c * 3 + 1] << 8) | pal[c * 3 + 2];
					}
				}
			}
		}
	}
}

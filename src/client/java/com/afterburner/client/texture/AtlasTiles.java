package com.afterburner.client.texture;

public final class AtlasTiles {
	private AtlasTiles() {
	}

	public interface Source {
		int width();

		int height();

		int argb(int x, int y);
	}

	public static void drawQuad(int[] dst, int dstW, int dstH, int ox, int oy, AtlasPlan.Sprite s, int level, Source src) {
		int qw = s.quadWidth(level), qh = s.quadHeight(level);
		int[] cols = lookup(qw, s.width(), s.padding(), src.width());
		int[] rows = lookup(qh, s.height(), s.padding(), src.height());
		for (int j = 0; j < qh; j++) {
			int y = oy + j;
			if (y < 0 || y >= dstH) continue;
			int base = y * dstW;
			for (int i = 0; i < qw; i++) {
				int x = ox + i;
				if (x < 0 || x >= dstW) continue;
				dst[base + x] = src.argb(cols[i], rows[j]);
			}
		}
	}

	private static int[] lookup(int quad, int size, int padding, int texels) {
		int[] map = new int[quad];
		for (int i = 0; i < quad; i++) {
			double u = -(double) padding / size + (i + 0.5) / quad * (1.0 + 2.0 * padding / size);
			int t = (int) Math.floor(u * texels);
			map[i] = t < 0 ? 0 : Math.min(t, texels - 1);
		}
		return map;
	}
}

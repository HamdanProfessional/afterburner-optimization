package com.afterburner.client.texture;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

public final class AtlasPlan {
	public record Sprite(int x, int y, int width, int height, int padding) {
		public int quadWidth(int level) {
			return (width + 2 * padding) >> level;
		}

		public int quadHeight(int level) {
			return (height + 2 * padding) >> level;
		}
	}

	public enum Mode {
		SPRITE,
		COMPOSITE
	}

	public final int width, height, mipLevel;
	public final Mode[] modes;

	private AtlasPlan(int width, int height, int mipLevel, Mode[] modes) {
		this.width = width;
		this.height = height;
		this.mipLevel = mipLevel;
		this.modes = modes;
	}

	public int levels() {
		return modes.length;
	}

	public int levelWidth(int level) {
		return Math.max(1, width >> level);
	}

	public int levelHeight(int level) {
		return Math.max(1, height >> level);
	}

	public record Result(@Nullable AtlasPlan plan, @Nullable String reason) {
	}

	public static Result make(int width, int height, int mipLevel, List<Sprite> sprites, int minMedianSize, long maxCompositePixels) {
		if (mipLevel < 2) return no("mip level " + mipLevel + " is below 2, the sprites' neighbours would share blocks");
		if (width % 4 != 0 || height % 4 != 0) return no("atlas size " + width + "x" + height + " is not a multiple of 4");
		if (sprites.isEmpty()) return no("no sprites");
		int[] widths = new int[sprites.size()];
		for (int i = 0; i < widths.length; i++) widths[i] = sprites.get(i).width();
		Arrays.sort(widths);
		int median = widths[widths.length / 2];
		if (median < minMedianSize) return no("median sprite size " + median + " is below " + minMedianSize + " (not a high-resolution pack)");
		for (Sprite s : sprites) {
			if (s.width() < 1 || s.height() < 1 || s.padding() < (1 << mipLevel) || s.padding() % (1 << mipLevel) != 0) {
				return no("sprite " + s + " has a padding that is not a multiple of 2^mip");
			}
			if (s.x() < 0 || s.y() < 0 || s.x() % (1 << mipLevel) != 0 || s.y() % (1 << mipLevel) != 0) {
				return no("sprite " + s + " does not start at a multiple of 2^mip");
			}
			if ((long) s.x() + s.width() + 2L * s.padding() > width || (long) s.y() + s.height() + 2L * s.padding() > height) {
				return no("sprite " + s + " reaches out of the atlas");
			}
		}
		Mode[] modes = new Mode[mipLevel + 1];
		for (int level = 0; level <= mipLevel; level++) {
			if (level <= mipLevel - 2 && spritesAlone(width, height, level, sprites)) {
				modes[level] = Mode.SPRITE;
			} else {
				long pixels = (long) Math.max(1, width >> level) * Math.max(1, height >> level);
				if (pixels > maxCompositePixels) return no("level " + level + " (" + pixels + " pixels) can't be put together as one image");
				modes[level] = Mode.COMPOSITE;
			}
		}
		return new Result(new AtlasPlan(width, height, mipLevel, modes), null);
	}

	private static Result no(String reason) {
		return new Result(null, reason);
	}

	public static int tileWidth(Sprite s, int level) {
		return (s.quadWidth(level) + 3) & ~3;
	}

	public static int tileHeight(Sprite s, int level) {
		return (s.quadHeight(level) + 3) & ~3;
	}

	private static boolean spritesAlone(int width, int height, int level, List<Sprite> sprites) {
		int lw = Math.max(1, width >> level), lh = Math.max(1, height >> level);
		if (lw % 4 != 0 || lh % 4 != 0) return false;
		int bw = lw / 4;
		BitSet used = new BitSet(bw * (lh / 4));
		for (Sprite s : sprites) {
			if ((s.x() & ((1 << level) - 1)) != 0 || (s.y() & ((1 << level) - 1)) != 0) return false;
			int x = s.x() >> level, y = s.y() >> level;
			if (x % 4 != 0 || y % 4 != 0) return false;
			int tw = tileWidth(s, level), th = tileHeight(s, level);
			if (x + tw > lw || y + th > lh) return false;
			for (int by = y / 4; by < (y + th) / 4; by++) {
				for (int bx = x / 4; bx < (x + tw) / 4; bx++) {
					int bit = by * bw + bx;
					if (used.get(bit)) return false;
					used.set(bit);
				}
			}
		}
		return true;
	}
}

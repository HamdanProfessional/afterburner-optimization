package com.afterburner.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import java.lang.reflect.Field;
import java.nio.IntBuffer;
import java.util.Arrays;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryUtil;

public final class FastMipmaps {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkMipmaps");
	private static final int MAX_PIXELS = 16 * 1024 * 1024;

	private static final int[] SRGB_TO_LINEAR = new int[256];
	private static final int[] LINEAR_TO_SRGB = new int[1024];
	private static final float[] LINEAR_FLOAT = new float[256];
	private static final boolean TABLES_OK;

	static {
		boolean ok = false;
		try {
			Field a = ARGB.class.getDeclaredField("SRGB_TO_LINEAR");
			Field b = ARGB.class.getDeclaredField("LINEAR_TO_SRGB");
			a.setAccessible(true);
			b.setAccessible(true);
			short[] s2l = (short[]) a.get(null);
			byte[] l2s = (byte[]) b.get(null);
			if (s2l.length == 256 && l2s.length == 1024) {
				for (int i = 0; i < 256; i++) {
					SRGB_TO_LINEAR[i] = s2l[i];
					LINEAR_FLOAT[i] = s2l[i] / 1023.0F;
				}
				for (int i = 0; i < 1024; i++) LINEAR_TO_SRGB[i] = l2s[i] & 0xFF;
				ok = true;
			}
		} catch (Throwable t) {
		}
		TABLES_OK = ok;
	}

	private static final class Scratch {
		int[] cur = new int[0], next = new int[0], nearest = new int[0], queue = new int[0];
	}

	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	private FastMipmaps() {
	}

	private static final java.util.concurrent.atomic.AtomicLong CHECKED = new java.util.concurrent.atomic.AtomicLong(), DIFFERENT = new java.util.concurrent.atomic.AtomicLong();

	public static void report(Identifier name, NativeImage[] fast, NativeImage[] reference) {
		boolean same = fast.length == reference.length;
		for (int i = 0; same && i < fast.length; i++) {
			same = fast[i].getWidth() == reference[i].getWidth() && fast[i].getHeight() == reference[i].getHeight()
				&& fast[i].getPixelBytes().equals(reference[i].getPixelBytes());
		}
		long checked = CHECKED.incrementAndGet();
		if (!same) {
			long different = DIFFERENT.incrementAndGet();
			com.mojang.logging.LogUtils.getLogger().error("[Afterburner] mipmap check: {} differs from vanilla ({} compared, {} different)", name, checked, different);
		} else if (checked % 500 == 0) {
			com.mojang.logging.LogUtils.getLogger().info("[Afterburner] mipmap check: {} compared, {} different", checked, DIFFERENT.get());
		}
	}

	public static boolean usable() {
		return TABLES_OK;
	}

	public static NativeImage[] generate(Identifier name, NativeImage[] currentMips, int newMipLevel, MipmapStrategy strategy, float alphaCutoffBias, Transparency transparency) {
		if (!TABLES_OK || currentMips.length != 1 || newMipLevel < 0) return null;
		NativeImage base = currentMips[0];
		if (base.isClosed() || base.format() != NativeImage.Format.RGBA) return null;
		int w = base.getWidth(), h = base.getHeight();
		if ((w >> newMipLevel) == 0 || (h >> newMipLevel) == 0) return null;
		long total = (long) w * h;
		if (total > MAX_PIXELS) return null;
		int n = (int) total;

		if (strategy == MipmapStrategy.AUTO) strategy = transparency.hasTransparent() ? MipmapStrategy.CUTOUT : MipmapStrategy.MEAN;
		boolean cutout = strategy == MipmapStrategy.CUTOUT || strategy == MipmapStrategy.STRICT_CUTOUT || strategy == MipmapStrategy.DARK_CUTOUT;

		Scratch sc = SCRATCH.get();
		if (sc.cur.length < n) sc.cur = new int[n];
		int[] cur = sc.cur;
		IntBuffer baseBuf = MemoryUtil.memIntBuffer(base.getPointer(), n);
		baseBuf.get(0, cur, 0, n);

		try {
			if (!name.getPath().startsWith("item/")) {
				if (strategy == MipmapStrategy.CUTOUT || strategy == MipmapStrategy.STRICT_CUTOUT) {
					solidify(sc, cur, w, h);
					baseBuf.put(0, cur, 0, n);
				} else if (strategy == MipmapStrategy.DARK_CUTOUT) {
					fillEmptyAreasWithDarkColor(cur, w, h);
					baseBuf.put(0, cur, 0, n);
				}
			}

			if (newMipLevel + 1 <= currentMips.length) return currentMips;

			NativeImage[] result = new NativeImage[newMipLevel + 1];
			result[0] = base;
			float cutoutRef = strategy == MipmapStrategy.STRICT_CUTOUT ? 0.3F : 0.5F;
			float originalCoverage = cutout ? alphaTestCoverage(cur, w, h, cutoutRef, 1.0F) : 0.0F;

			int lastW = w, lastH = h;
			int[] src = cur;
			int[] dst = sc.next;
			for (int level = 1; level <= newMipLevel; level++) {
				int nw = lastW >> 1, nh = lastH >> 1;
				NativeImage data = new NativeImage(nw, nh, false);
				int count = nw * nh;
				if (dst.length < count) dst = new int[count];
				if (strategy == MipmapStrategy.DARK_CUTOUT) {
					downscaleDark(src, lastW, dst, nw, nh);
				} else {
					downscaleMean(src, lastW, dst, nw, nh);
				}
				if (cutout) scaleAlphaToCoverage(dst, nw, nh, originalCoverage, cutoutRef, alphaCutoffBias);
				MemoryUtil.memIntBuffer(data.getPointer(), count).put(0, dst, 0, count);
				result[level] = data;
				int[] spare = src;
				src = dst;
				dst = spare;
				lastW = nw;
				lastH = nh;
			}
			return result;
		} finally {
			if (sc.cur.length > (1 << 22)) sc.cur = new int[0];
			if (sc.next.length > (1 << 22)) sc.next = new int[0];
			if (sc.nearest.length > (1 << 22)) { sc.nearest = new int[0]; sc.queue = new int[0]; }
		}
	}

	private static void downscaleMean(int[] src, int srcW, int[] dst, int nw, int nh) {
		final int[] s2l = SRGB_TO_LINEAR, l2s = LINEAR_TO_SRGB;
		for (int y = 0; y < nh; y++) {
			int r0 = 2 * y * srcW, r1 = r0 + srcW, o = y * nw;
			for (int x = 0; x < nw; x++, r0 += 2, r1 += 2) {
				int p1 = src[r0], p2 = src[r0 + 1], p3 = src[r1], p4 = src[r1 + 1];
				int a = ((p1 >>> 24) + (p2 >>> 24) + (p3 >>> 24) + (p4 >>> 24)) / 4;
				int c0 = l2s[(s2l[p1 & 0xFF] + s2l[p2 & 0xFF] + s2l[p3 & 0xFF] + s2l[p4 & 0xFF]) / 4];
				int c1 = l2s[(s2l[p1 >> 8 & 0xFF] + s2l[p2 >> 8 & 0xFF] + s2l[p3 >> 8 & 0xFF] + s2l[p4 >> 8 & 0xFF]) / 4];
				int c2 = l2s[(s2l[p1 >> 16 & 0xFF] + s2l[p2 >> 16 & 0xFF] + s2l[p3 >> 16 & 0xFF] + s2l[p4 >> 16 & 0xFF]) / 4];
				dst[o + x] = a << 24 | c2 << 16 | c1 << 8 | c0;
			}
		}
	}

	private static void downscaleDark(int[] src, int srcW, int[] dst, int nw, int nh) {
		final float[] lin = LINEAR_FLOAT;
		final int[] l2s = LINEAR_TO_SRGB;
		for (int y = 0; y < nh; y++) {
			int r0 = 2 * y * srcW, r1 = r0 + srcW, o = y * nw;
			for (int x = 0; x < nw; x++, r0 += 2, r1 += 2) {
				float aT = 0.0F, c0T = 0.0F, c1T = 0.0F, c2T = 0.0F;
				for (int k = 0; k < 4; k++) {
					int p = k == 0 ? src[r0] : k == 1 ? src[r0 + 1] : k == 2 ? src[r1] : src[r1 + 1];
					if (p >>> 24 != 0) {
						aT += lin[p >>> 24];
						c0T += lin[p & 0xFF];
						c1T += lin[p >> 8 & 0xFF];
						c2T += lin[p >> 16 & 0xFF];
					}
				}
				aT /= 4.0F;
				c0T /= 4.0F;
				c1T /= 4.0F;
				c2T /= 4.0F;
				dst[o + x] = l2s[(int) Math.floor(aT * 1023.0F)] << 24 | l2s[(int) Math.floor(c2T * 1023.0F)] << 16
					| l2s[(int) Math.floor(c1T * 1023.0F)] << 8 | l2s[(int) Math.floor(c0T * 1023.0F)];
			}
		}
	}

	static float alphaTestCoverage(int[] px, int width, int height, float alphaRef, float alphaScale) {
		float[] sa = new float[256];
		for (int a = 0; a < 256; a++) sa[a] = Math.clamp(a / 255.0F * alphaScale, 0.0F, 1.0F);
		float[] uniform = new float[256];
		Arrays.fill(uniform, -1.0F);
		final float[] fxs = new float[4], ofxs = new float[4];
		for (int i = 0; i < 4; i++) {
			fxs[i] = (i + 0.5F) / 4.0F;
			ofxs[i] = 1.0F - fxs[i];
		}
		float coverage = 0.0F;
		for (int y = 0; y < height - 1; y++) {
			int rowA = y * width, rowB = rowA + width;
			int pA = px[rowA] >>> 24, pC = px[rowB] >>> 24;
			for (int x = 0; x < width - 1; x++) {
				int pB = px[rowA + x + 1] >>> 24, pD = px[rowB + x + 1] >>> 24;
				float alpha00 = sa[pA], alpha10 = sa[pB], alpha01 = sa[pC], alpha11 = sa[pD];
				float texelCoverage;
				if (alpha00 == alpha10 && alpha00 == alpha01 && alpha00 == alpha11) {
					texelCoverage = uniform[pA];
					if (texelCoverage < 0.0F) {
						texelCoverage = subsamples(alpha00, alpha10, alpha01, alpha11, alphaRef, fxs, ofxs);
						uniform[pA] = texelCoverage;
					}
				} else {
					texelCoverage = subsamples(alpha00, alpha10, alpha01, alpha11, alphaRef, fxs, ofxs);
				}
				coverage += texelCoverage / 16.0F;
				pA = pB;
				pC = pD;
			}
		}
		return coverage / ((width - 1) * (height - 1));
	}

	private static float subsamples(float alpha00, float alpha10, float alpha01, float alpha11, float alphaRef, float[] fxs, float[] ofxs) {
		float texelCoverage = 0.0F;
		for (int sy = 0; sy < 4; sy++) {
			float fy = (sy + 0.5F) / 4.0F;
			float ofy = 1.0F - fy;
			for (int sx = 0; sx < 4; sx++) {
				float fx = fxs[sx], ofx = ofxs[sx];
				float alpha = alpha00 * ofx * ofy + alpha10 * fx * ofy + alpha01 * ofx * fy + alpha11 * fx * fy;
				if (alpha > alphaRef) texelCoverage++;
			}
		}
		return texelCoverage;
	}

	private static void scaleAlphaToCoverage(int[] px, int width, int height, float desiredCoverage, float alphaRef, float alphaCutoffBias) {
		float minAlphaScale = 0.0F;
		float maxAlphaScale = 4.0F;
		float alphaScale = 1.0F;
		float bestAlphaScale = 1.0F;
		float bestError = Float.MAX_VALUE;
		for (int i = 0; i < 5; i++) {
			float currentCoverage = alphaTestCoverage(px, width, height, alphaRef, alphaScale);
			float error = Math.abs(currentCoverage - desiredCoverage);
			if (error < bestError) {
				bestError = error;
				bestAlphaScale = alphaScale;
			}
			if (currentCoverage < desiredCoverage) {
				minAlphaScale = alphaScale;
			} else {
				if (!(currentCoverage > desiredCoverage)) break;
				maxAlphaScale = alphaScale;
			}
			alphaScale = (minAlphaScale + maxAlphaScale) * 0.5F;
		}
		int[] newAlpha = new int[256];
		for (int a = 0; a < 256; a++) {
			float alpha = a / 255.0F;
			alpha = alpha * bestAlphaScale + alphaCutoffBias + 0.025F;
			alpha = Math.clamp(alpha, 0.0F, 1.0F);
			newAlpha[a] = (int) Math.floor(alpha * 255.0F) << 24;
		}
		int n = width * height;
		for (int i = 0; i < n; i++) {
			int p = px[i];
			px[i] = newAlpha[p >>> 24] | p & 0xFFFFFF;
		}
	}

	private static void solidify(Scratch sc, int[] px, int width, int height) {
		int n = width * height;
		int stride = width + 2;
		int padded = stride * (height + 2);
		if (sc.nearest.length < padded) sc.nearest = new int[padded];
		if (sc.queue.length < n) sc.queue = new int[n];
		int[] near = sc.nearest, queue = sc.queue;
		Arrays.fill(near, 0, stride, -1);
		Arrays.fill(near, padded - stride, padded, -1);
		boolean anyHidden = false;
		for (int y = 0; y < height; y++) {
			int o = (y + 1) * stride;
			near[o] = -1;
			near[o + stride - 1] = -1;
			int row = y * width;
			for (int x = 0; x < width; x++) {
				int color = px[row + x];
				if (color >>> 24 != 0) {
					near[o + 1 + x] = color;
				} else {
					near[o + 1 + x] = 0;
					anyHidden = true;
				}
			}
		}
		if (!anyHidden) return;
		int head = 0, tail = 0;
		for (int x = 0; x < width; x++) {
			for (int pos = stride + 1 + x, y = 0; y < height; y++, pos += stride) {
				if (near[pos] != 0) queue[tail++] = pos;
			}
		}
		while (head < tail) {
			int pos = queue[head++];
			int color = near[pos];
			if (near[pos + 1] == 0) {
				near[pos + 1] = color;
				queue[tail++] = pos + 1;
			}
			if (near[pos - 1] == 0) {
				near[pos - 1] = color;
				queue[tail++] = pos - 1;
			}
			if (near[pos + stride] == 0) {
				near[pos + stride] = color;
				queue[tail++] = pos + stride;
			}
			if (near[pos - stride] == 0) {
				near[pos - stride] = color;
				queue[tail++] = pos - stride;
			}
		}
		for (int y = 0; y < height; y++) {
			int o = (y + 1) * stride + 1, row = y * width;
			for (int x = 0; x < width; x++) {
				if (px[row + x] >>> 24 == 0) px[row + x] = near[o + x] & 0xFFFFFF;
			}
		}
	}

	private static void fillEmptyAreasWithDarkColor(int[] px, int width, int height) {
		int darkest = -1;
		int minBrightness = Integer.MAX_VALUE;
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				int color = px[x + y * width];
				if (color >>> 24 != 0) {
					int brightness = (color & 0xFF) + (color >> 8 & 0xFF) + (color >> 16 & 0xFF);
					if (brightness < minBrightness) {
						minBrightness = brightness;
						darkest = color;
					}
				}
			}
		}
		int dark = 3 * (darkest >> 16 & 0xFF) / 4 << 16 | 3 * (darkest >> 8 & 0xFF) / 4 << 8 | 3 * (darkest & 0xFF) / 4;
		for (int i = 0; i < width * height; i++) {
			if (px[i] >>> 24 == 0) px[i] = dark;
		}
	}
}

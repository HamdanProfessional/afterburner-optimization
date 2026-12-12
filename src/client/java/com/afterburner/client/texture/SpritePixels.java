package com.afterburner.client.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;

public final class SpritePixels {
	private SpritePixels() {
	}

	public static AlphaMask maskOf(NativeImage image, Transparency transparency) {
		return AlphaMask.of(image.getWidth(), image.getHeight(), transparency.hasTransparent(), transparency.hasTranslucent(), (x, y) -> image.getPixel(x, y) >>> 24);
	}

	public static int average(NativeImage image, int frameWidth, int frameHeight) {
		int step = Math.max(1, Math.max(frameWidth, frameHeight) / 16);
		long r = 0, g = 0, b = 0, a = 0, n = 0;
		for (int y = 0; y < frameHeight; y += step) {
			for (int x = 0; x < frameWidth; x += step) {
				int argb = image.getPixel(x, y);
				int alpha = argb >>> 24;
				r += (long) (argb >> 16 & 255) * alpha;
				g += (long) (argb >> 8 & 255) * alpha;
				b += (long) (argb & 255) * alpha;
				a += alpha;
				n++;
			}
		}
		if (a == 0) return 0;
		int coverage = (int) Math.min(255, a / Math.max(1, n));
		return coverage << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
	}

	public static NativeImage scale(NativeImage image, int fw, int fh, int tw, int th) {
		int w = image.getWidth(), h = image.getHeight();
		int cols = w / fw, rows = h / fh;
		boolean hard = true;
		for (int y = 0; y < h && hard; y++) {
			for (int x = 0; x < w; x++) {
				int a = image.getPixel(x, y) >>> 24;
				if (a != 0 && a != 255) {
					hard = false;
					break;
				}
			}
		}
		NativeImage out = new NativeImage(cols * tw, rows * th, false);
		try {
			int[] frame = new int[fw * fh];
			for (int fy = 0; fy < rows; fy++) {
				for (int fx = 0; fx < cols; fx++) {
					for (int y = 0; y < fh; y++) {
						for (int x = 0; x < fw; x++) frame[y * fw + x] = image.getPixel(fx * fw + x, fy * fh + y);
					}
					int[] scaled = SpriteScaler.scaleFrame(frame, fw, fh, tw, th, hard);
					for (int y = 0; y < th; y++) {
						for (int x = 0; x < tw; x++) out.setPixel(fx * tw + x, fy * th + y, scaled[y * tw + x]);
					}
				}
			}
		} catch (RuntimeException | Error e) {
			out.close();
			throw e;
		}
		return out;
	}
}

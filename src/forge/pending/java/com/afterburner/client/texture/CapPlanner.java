package com.afterburner.client.texture;

import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.resources.Identifier;

import java.util.List;

public final class CapPlanner {
	public record Sprite(Identifier name, int imageWidth, int imageHeight, int frameWidth, int frameHeight) {
	}

	public record Plan(int cap, String reason, int biggestFrame, long bytesFull, long bytesAtCap) {
	}

	private static final int[] STEPS = {2048, 1536, 1024, 768, 512, 384, 256, 192, 128, 96, 64, 48, 32, 16};
	private static final int MIP = 4;

	private CapPlanner() {
	}

	public static Plan choose(List<Sprite> sprites, int extraSprites, int maxTexture, int anisotropyBit, long memoryBudget, int userCap) {
		int biggest = 0;
		for (Sprite s : sprites) biggest = Math.max(biggest, Math.max(s.frameWidth, s.frameHeight));
		long full = bytes(sprites, 0);
		int start = userCap > 0 && userCap < biggest ? userCap : 0;
		String why = null;
		for (int i = -1; i < STEPS.length; i++) {
			int cap = i < 0 ? start : STEPS[i];
			if (i >= 0 && (cap >= biggest || (start > 0 && cap >= start))) continue;
			long bytes = bytes(sprites, cap);
			boolean memory = bytes <= memoryBudget;
			boolean fits = memory ? fits(sprites, extraSprites, cap, maxTexture, anisotropyBit) : paddedArea(sprites, cap, anisotropyBit) <= (double) maxTexture * maxTexture;
			if (fits && memory) {
				if (i < 0) return new Plan(0, "", biggest, full, bytes);
				return new Plan(cap, why, biggest, full, bytes);
			}
			if (why == null) why = !fits && !memory ? "does not fit the graphics card's largest texture (" + maxTexture + ") or the memory to spare"
					: !fits ? "does not fit the graphics card's largest texture (" + maxTexture + ")" : "would take more memory than the computer has to spare";
		}
		return new Plan(STEPS[STEPS.length - 1], why, biggest, full, bytes(sprites, STEPS[STEPS.length - 1]));
	}

	public static long bytes(List<Sprite> sprites, int cap) {
		long total = 0;
		for (Sprite s : sprites) {
			int[] to = SpriteScaler.sizeFor(s.frameWidth, s.frameHeight, cap);
			long w = (long) (s.imageWidth / Math.max(1, s.frameWidth)) * to[0], h = (long) (s.imageHeight / Math.max(1, s.frameHeight)) * to[1];
			total += w * h * 4;
		}
		return total + total / 3;
	}

	public static boolean fits(List<Sprite> sprites, int extraSprites, int cap, int maxTexture, int anisotropyBit) {
		if (paddedArea(sprites, cap, anisotropyBit) > (double) maxTexture * maxTexture) return false;
		Stitcher<Entry> stitcher = new Stitcher<>(maxTexture, maxTexture, MIP, anisotropyBit);
		for (Sprite s : sprites) {
			int[] to = SpriteScaler.sizeFor(s.frameWidth, s.frameHeight, cap);
			stitcher.registerSprite(new Entry(s.name, to[0], to[1]));
		}
		for (int i = 0; i < extraSprites; i++) stitcher.registerSprite(new Entry(Identifier.withDefaultNamespace("unknown/" + i), 16, 16));
		try {
			stitcher.stitch();
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	static double paddedArea(List<Sprite> sprites, int cap, int anisotropyBit) {
		int padding = 1 << MIP << Math.max(0, Math.min(4, anisotropyBit - 1));
		double area = 0;
		for (Sprite s : sprites) {
			int[] to = SpriteScaler.sizeFor(s.frameWidth, s.frameHeight, cap);
			area += (double) (to[0] + 2 * padding) * (to[1] + 2 * padding);
		}
		return area;
	}

	private record Entry(Identifier name, int width, int height) implements Stitcher.Entry {
	}

	public static long memoryBudget() {
		String flag = System.getProperty("afterburner.textureBudgetMb");
		if (flag != null) {
			try {
				return Long.parseLong(flag.strip()) << 20;
			} catch (NumberFormatException ignored) {
			}
		}
		long free = freePhysical();
		long budget = free > 0 ? free / 3 : 1536L << 20;
		return Math.max(budget, 192L << 20);
	}

	static long freePhysical() {
		try {
			if (java.lang.management.ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
				return os.getFreeMemorySize();
			}
		} catch (Throwable ignored) {
		}
		return -1;
	}
}

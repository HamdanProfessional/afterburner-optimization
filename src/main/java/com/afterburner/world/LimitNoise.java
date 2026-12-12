package com.afterburner.world;

import com.afterburner.mixin.world.NoiseImprovedAccessor;
import com.afterburner.mixin.world.NoiseOctavesAccessor;
import java.util.Arrays;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.gen.NoiseGeneratorImproved;
import net.minecraft.world.gen.NoiseGeneratorOctaves;

public final class LimitNoise {
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkNoise");
	private static long checked, wrong;

	private LimitNoise() {
	}

	public static boolean usable(NoiseGeneratorOctaves noise, double[] main, int points, int ySize) {
		return noise.getClass() == NoiseGeneratorOctaves.class && main != null && main.length == points && ySize > 1;
	}

	public static boolean[] lowerUsed(double[] main) {
		boolean[] used = new boolean[main.length];
		for (int i = 0; i < main.length; i++) used[i] = !(blend(main[i]) > 1.0D);
		return used;
	}

	public static boolean[] upperUsed(double[] main) {
		boolean[] used = new boolean[main.length];
		for (int i = 0; i < main.length; i++) used[i] = !(blend(main[i]) < 0.0D);
		return used;
	}

	private static double blend(double main) {
		return (main / 10.0D + 1.0D) / 2.0D;
	}

	public static double[] fill(NoiseGeneratorOctaves noise, double[] array, int xOffset, int yOffset, int zOffset, int xSize, int ySize, int zSize,
			double xScale, double yScale, double zScale, boolean[] used) {
		NoiseGeneratorImproved[] octaves = ((NoiseOctavesAccessor) noise).afterburner$octaves();
		int[][] permutations = new int[octaves.length][];
		for (int i = 0; i < octaves.length; i++) permutations[i] = ((NoiseImprovedAccessor) octaves[i]).afterburner$permutations();
		array = fill(octaves, permutations, array, xOffset, yOffset, zOffset, xSize, ySize, zSize, xScale, yScale, zScale, used);
		if (CHECK) check(noise, array, xOffset, yOffset, zOffset, xSize, ySize, zSize, xScale, yScale, zScale, used);
		return array;
	}

	public static double[] fill(NoiseGeneratorImproved[] octaves, int[][] permutations, double[] array, int xOffset, int yOffset, int zOffset,
			int xSize, int ySize, int zSize, double xScale, double yScale, double zScale, boolean[] used) {
		if (array == null) {
			array = new double[xSize * ySize * zSize];
		} else {
			Arrays.fill(array, 0.0D);
		}
		double d3 = 1.0D;
		for (int o = 0; o < octaves.length; o++) {
			NoiseGeneratorImproved octave = octaves[o];
			double d0 = (double) xOffset * d3 * xScale;
			double d1 = (double) yOffset * d3 * yScale;
			double d2 = (double) zOffset * d3 * zScale;
			long k = MathHelper.lfloor(d0);
			long l = MathHelper.lfloor(d2);
			d0 = d0 - (double) k;
			d2 = d2 - (double) l;
			k = k % 16777216L;
			l = l % 16777216L;
			d0 = d0 + (double) k;
			d2 = d2 + (double) l;
			octave(octave, permutations[o], array, d0, d1, d2, xSize, ySize, zSize, xScale * d3, yScale * d3, zScale * d3, d3, used);
			d3 /= 2.0D;
		}
		return array;
	}

	private static void octave(NoiseGeneratorImproved gen, int[] p, double[] noiseArray, double xOffset, double yOffset, double zOffset, int xSize, int ySize, int zSize,
			double xScale, double yScale, double zScale, double noiseScale, boolean[] used) {
		double d0 = 1.0D / noiseScale;
		int i = 0;
		for (int l2 = 0; l2 < xSize; ++l2) {
			double d5 = xOffset + (double) l2 * xScale + gen.xCoord;
			int i3 = (int) d5;
			if (d5 < (double) i3) {
				--i3;
			}
			int j3 = i3 & 255;
			d5 = d5 - (double) i3;
			double d6 = d5 * d5 * d5 * (d5 * (d5 * 6.0D - 15.0D) + 10.0D);
			for (int k3 = 0; k3 < zSize; ++k3) {
				double d7 = zOffset + (double) k3 * zScale + gen.zCoord;
				int l3 = (int) d7;
				if (d7 < (double) l3) {
					--l3;
				}
				int i4 = l3 & 255;
				d7 = d7 - (double) l3;
				double d8 = d7 * d7 * d7 * (d7 * (d7 * 6.0D - 15.0D) + 10.0D);
				int top = ySize;
				while (top > 0 && !used[i + top - 1]) top--;
				if (top == 0) {
					i += ySize;
					continue;
				}
				int k = -1;
				double runY = 0.0D;
				boolean stale = true;
				double d1 = 0.0D, d2 = 0.0D, d3 = 0.0D, d4 = 0.0D;
				int columnEnd = i + ySize;
				for (int j4 = 0; j4 < top; ++j4) {
					double d9 = yOffset + (double) j4 * yScale + gen.yCoord;
					int k4 = (int) d9;
					if (d9 < (double) k4) {
						--k4;
					}
					int l4 = k4 & 255;
					d9 = d9 - (double) k4;
					if (j4 == 0 || l4 != k) {
						k = l4;
						runY = d9;
						stale = true;
					}
					if (used[i]) {
						if (stale) {
							int l = p[j3] + l4;
							int i1 = p[l] + i4;
							int j1 = p[l + 1] + i4;
							int k1 = p[j3 + 1] + l4;
							int l1 = p[k1] + i4;
							int i2 = p[k1 + 1] + i4;
							d1 = gen.lerp(d6, gen.grad(p[i1], d5, runY, d7), gen.grad(p[l1], d5 - 1.0D, runY, d7));
							d2 = gen.lerp(d6, gen.grad(p[j1], d5, runY - 1.0D, d7), gen.grad(p[i2], d5 - 1.0D, runY - 1.0D, d7));
							d3 = gen.lerp(d6, gen.grad(p[i1 + 1], d5, runY, d7 - 1.0D), gen.grad(p[l1 + 1], d5 - 1.0D, runY, d7 - 1.0D));
							d4 = gen.lerp(d6, gen.grad(p[j1 + 1], d5, runY - 1.0D, d7 - 1.0D), gen.grad(p[i2 + 1], d5 - 1.0D, runY - 1.0D, d7 - 1.0D));
							stale = false;
						}
						double d10 = d9 * d9 * d9 * (d9 * (d9 * 6.0D - 15.0D) + 10.0D);
						double d11 = gen.lerp(d10, d1, d2);
						double d12 = gen.lerp(d10, d3, d4);
						double d13 = gen.lerp(d8, d11, d12);
						noiseArray[i] += d13 * d0;
					}
					i++;
				}
				i = columnEnd;
			}
		}
	}

	private static synchronized void check(NoiseGeneratorOctaves noise, double[] array, int xOffset, int yOffset, int zOffset, int xSize, int ySize, int zSize,
			double xScale, double yScale, double zScale, boolean[] used) {
		double[] full = noise.generateNoiseOctaves(null, xOffset, yOffset, zOffset, xSize, ySize, zSize, xScale, yScale, zScale);
		int bad = 0;
		for (int i = 0; i < full.length; i++) {
			if (used[i] && Double.doubleToRawLongBits(full[i]) != Double.doubleToRawLongBits(array[i])) bad++;
		}
		checked++;
		if (bad > 0) wrong++;
		if (bad > 0 && wrong <= 20 || checked % 1000 == 0) {
			com.afterburner.Afterburner.LOGGER.info("Noise check: {} fills, {} with differences (this one: {} of {} points differ)", checked, wrong, bad, full.length);
		}
	}
}

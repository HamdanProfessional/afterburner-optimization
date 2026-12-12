package com.afterburner.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.Random;
import net.minecraft.world.gen.NoiseGeneratorImproved;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import org.junit.jupiter.api.Test;

class LimitNoiseTest {
	private static final float COORDINATE_SCALE = 684.412F, HEIGHT_SCALE = 684.412F;
	private static final float MAIN_X = 80.0F, MAIN_Y = 160.0F, MAIN_Z = 80.0F;

	private static final class World {
		final NoiseGeneratorOctaves min, max, main;
		final NoiseGeneratorImproved[] minOctaves, maxOctaves;
		final int[][] minPerms, maxPerms;

		World(long seed) throws ReflectiveOperationException {
			Random rand = new Random(seed);
			min = new NoiseGeneratorOctaves(rand, 16);
			max = new NoiseGeneratorOctaves(rand, 16);
			main = new NoiseGeneratorOctaves(rand, 8);
			minOctaves = octaves(min);
			maxOctaves = octaves(max);
			minPerms = permutations(minOctaves);
			maxPerms = permutations(maxOctaves);
		}
	}

	private static NoiseGeneratorImproved[] octaves(NoiseGeneratorOctaves noise) throws ReflectiveOperationException {
		Field f = NoiseGeneratorOctaves.class.getDeclaredField("generatorCollection");
		f.setAccessible(true);
		return (NoiseGeneratorImproved[]) f.get(noise);
	}

	private static int[][] permutations(NoiseGeneratorImproved[] octaves) throws ReflectiveOperationException {
		Field f = NoiseGeneratorImproved.class.getDeclaredField("permutations");
		f.setAccessible(true);
		int[][] result = new int[octaves.length][];
		for (int i = 0; i < octaves.length; i++) result[i] = (int[]) f.get(octaves[i]);
		return result;
	}

	private static double[] main(World w, int x, int z) {
		return w.main.generateNoiseOctaves(null, x, 0, z, 5, 33, 5, COORDINATE_SCALE / MAIN_X, HEIGHT_SCALE / MAIN_Y, COORDINATE_SCALE / MAIN_Z);
	}

	private static final class Shape {
		final String name;
		final int xSize, ySize, zSize, step;
		final double mainX, mainY, mainZ, limitX, limitY, limitZ;

		Shape(String name, int xSize, int ySize, int zSize, int step, double mainX, double mainY, double mainZ, double limitX, double limitY, double limitZ) {
			this.name = name;
			this.xSize = xSize;
			this.ySize = ySize;
			this.zSize = zSize;
			this.step = step;
			this.mainX = mainX;
			this.mainY = mainY;
			this.mainZ = mainZ;
			this.limitX = limitX;
			this.limitY = limitY;
			this.limitZ = limitZ;
		}
	}

	private static final Shape[] SHAPES = {
			new Shape("overworld", 5, 33, 5, 4, COORDINATE_SCALE / MAIN_X, HEIGHT_SCALE / MAIN_Y, COORDINATE_SCALE / MAIN_Z, COORDINATE_SCALE, HEIGHT_SCALE,
					COORDINATE_SCALE),
			new Shape("nether", 5, 17, 5, 4, 8.555150000000001D, 34.2206D, 8.555150000000001D, 684.412D, 2053.236D, 684.412D),
			new Shape("end", 3, 33, 3, 2, 1368.824D / 80.0D, 4.277575000000001D, 1368.824D / 80.0D, 1368.824D, 684.412D, 1368.824D),
	};

	@Test
	void sameBitsAsTheGame() throws ReflectiveOperationException {
		for (Shape s : SHAPES) {
			Random pick = new Random(12345);
			long points = 0, skipped = 0;
			for (int world = 0; world < 8; world++) {
				World w = new World(pick.nextLong());
				for (int c = 0; c < 300; c++) {
					int range = c % 3 == 0 ? 200 : c % 3 == 1 ? 200_000 : 8_000_000;
					int x = (pick.nextInt(2 * range) - range) * s.step, z = (pick.nextInt(2 * range) - range) * s.step;
					double[] main = w.main.generateNoiseOctaves(null, x, 0, z, s.xSize, s.ySize, s.zSize, s.mainX, s.mainY, s.mainZ);
					boolean[] lower = LimitNoise.lowerUsed(main), upper = LimitNoise.upperUsed(main);
					double[] fullMin = w.min.generateNoiseOctaves(null, x, 0, z, s.xSize, s.ySize, s.zSize, s.limitX, s.limitY, s.limitZ);
					double[] fullMax = w.max.generateNoiseOctaves(null, x, 0, z, s.xSize, s.ySize, s.zSize, s.limitX, s.limitY, s.limitZ);
					double[] ourMin = LimitNoise.fill(w.minOctaves, w.minPerms, null, x, 0, z, s.xSize, s.ySize, s.zSize, s.limitX, s.limitY, s.limitZ, lower);
					double[] ourMax = LimitNoise.fill(w.maxOctaves, w.maxPerms, null, x, 0, z, s.xSize, s.ySize, s.zSize, s.limitX, s.limitY, s.limitZ, upper);
					for (int i = 0; i < main.length; i++) {
						if (lower[i]) assertEquals(Double.doubleToRawLongBits(fullMin[i]), Double.doubleToRawLongBits(ourMin[i]), s.name + " lower limit, point " + i);
						else skipped++;
						if (upper[i]) assertEquals(Double.doubleToRawLongBits(fullMax[i]), Double.doubleToRawLongBits(ourMax[i]), s.name + " upper limit, point " + i);
						else skipped++;
						double d4 = (main[i] / 10.0D + 1.0D) / 2.0D;
						double vanilla = clampedLerp(fullMin[i] / 512.0D, fullMax[i] / 512.0D, d4);
						double ours = clampedLerp(ourMin[i] / 512.0D, ourMax[i] / 512.0D, d4);
						assertEquals(Double.doubleToRawLongBits(vanilla), Double.doubleToRawLongBits(ours), s.name + " blend, point " + i);
						points += 2;
					}
				}
			}
			System.out.printf("LimitNoise %s: %,d limit points, %,d (%.1f%%) not needed%n", s.name, points, skipped, 100.0 * skipped / points);
		}
	}

	private static double clampedLerp(double lower, double upper, double slide) {
		if (slide < 0.0D) return lower;
		return slide > 1.0D ? upper : lower + (upper - lower) * slide;
	}

	@Test
	void timing() throws ReflectiveOperationException {
		World w = new World(42L);
		int chunks = 3000;
		int[] xs = new int[chunks], zs = new int[chunks];
		double[][] mains = new double[chunks][];
		Random pick = new Random(7);
		for (int i = 0; i < chunks; i++) {
			xs[i] = (pick.nextInt(4000) - 2000) * 4;
			zs[i] = (pick.nextInt(4000) - 2000) * 4;
			mains[i] = main(w, xs[i], zs[i]);
		}
		double sink = 0;
		long bestGame = Long.MAX_VALUE, bestOurs = Long.MAX_VALUE;
		boolean[][] lowers = new boolean[chunks][], uppers = new boolean[chunks][];
		for (int i = 0; i < chunks; i++) {
			lowers[i] = LimitNoise.lowerUsed(mains[i]);
			uppers[i] = LimitNoise.upperUsed(mains[i]);
		}
		double[] a = null, b = null;
		for (int round = 0; round < 11; round++) {
			long t0 = System.nanoTime();
			for (int i = 0; i < chunks; i++) {
				a = w.min.generateNoiseOctaves(a, xs[i], 0, zs[i], 5, 33, 5, COORDINATE_SCALE, HEIGHT_SCALE, COORDINATE_SCALE);
				b = w.max.generateNoiseOctaves(b, xs[i], 0, zs[i], 5, 33, 5, COORDINATE_SCALE, HEIGHT_SCALE, COORDINATE_SCALE);
				sink += a[7] + b[9];
			}
			if (round >= 3) bestGame = Math.min(bestGame, System.nanoTime() - t0);
		}
		for (int round = 0; round < 11; round++) {
			long t0 = System.nanoTime();
			for (int i = 0; i < chunks; i++) {
				a = LimitNoise.fill(w.minOctaves, w.minPerms, a, xs[i], 0, zs[i], 5, 33, 5, COORDINATE_SCALE, HEIGHT_SCALE, COORDINATE_SCALE, lowers[i]);
				b = LimitNoise.fill(w.maxOctaves, w.maxPerms, b, xs[i], 0, zs[i], 5, 33, 5, COORDINATE_SCALE, HEIGHT_SCALE, COORDINATE_SCALE, uppers[i]);
				sink += a[7] + b[9];
			}
			if (round >= 3) bestOurs = Math.min(bestOurs, System.nanoTime() - t0);
		}
		System.out.printf("LimitNoise timing (best of 8): game %.1f us/chunk, ours %.1f us/chunk (%.0f%% less)%n", bestGame / 1e3 / chunks,
				bestOurs / 1e3 / chunks, 100.0 - 100.0 * bestOurs / bestGame);
		System.out.println("(sink " + sink + ")");
	}
}

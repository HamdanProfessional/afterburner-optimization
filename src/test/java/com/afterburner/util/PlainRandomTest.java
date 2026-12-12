package com.afterburner.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class PlainRandomTest {
	private static final long[] EDGE_SEEDS = {0, -1, Long.MIN_VALUE, Long.MAX_VALUE};

	@Test
	void sameNumbers() {
		Random seeds = new Random(1234);
		for (int round = 0; round < 2000; round++) {
			long seed = round < EDGE_SEEDS.length ? EDGE_SEEDS[round] : seeds.nextLong();
			Random game = new Random(seed);
			Random plain = new PlainRandom(seed);
			for (int i = 0; i < 300; i++) {
				switch (seeds.nextInt(12)) {
					case 0:
						assertEquals(game.nextInt(), plain.nextInt());
						break;
					case 1: {
						int bound = 1 + seeds.nextInt(i % 2 == 0 ? 64 : Integer.MAX_VALUE);
						assertEquals(game.nextInt(bound), plain.nextInt(bound));
						break;
					}
					case 2:
						assertEquals(game.nextLong(), plain.nextLong());
						break;
					case 3:
						assertEquals(game.nextDouble(), plain.nextDouble());
						break;
					case 4:
						assertEquals(game.nextFloat(), plain.nextFloat());
						break;
					case 5:
						assertEquals(game.nextBoolean(), plain.nextBoolean());
						break;
					case 6:
						assertEquals(game.nextGaussian(), plain.nextGaussian());
						break;
					case 7: {
						byte[] a = new byte[seeds.nextInt(20)];
						byte[] b = new byte[a.length];
						game.nextBytes(a);
						plain.nextBytes(b);
						assertArrayEquals(a, b);
						break;
					}
					case 8: {
						long reseed = seeds.nextLong();
						game.setSeed(reseed);
						plain.setSeed(reseed);
						break;
					}
					case 9:
						assertEquals(game.nextInt(16), plain.nextInt(16));
						break;
					case 10:
						assertEquals(game.ints(3, 0, 7).sum(), plain.ints(3, 0, 7).sum());
						break;
					default:
						assertEquals(game.nextInt(1 << 20), plain.nextInt(1 << 20));
						break;
				}
			}
		}
	}

	@Test
	void unseededDiffer() {
		Random a = new PlainRandom();
		Random b = new PlainRandom();
		boolean differ = false;
		for (int i = 0; i < 8; i++) differ |= a.nextLong() != b.nextLong();
		assertTrue(differ);
	}
}

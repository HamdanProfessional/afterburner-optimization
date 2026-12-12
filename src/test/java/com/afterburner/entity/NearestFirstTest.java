package com.afterburner.entity;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class NearestFirstTest {
	private static final class Candidate {
		final double distance;

		Candidate(double distance) {
			this.distance = distance;
		}
	}

	@Test
	void sameFirstAsTheSort() {
		Random random = new Random(99);
		for (int round = 0; round < 20_000; round++) {
			int size = random.nextInt(12);
			List<Candidate> list = new ArrayList<>();
			for (int i = 0; i < size; i++) {
				list.add(new Candidate(random.nextBoolean() ? random.nextInt(4) : random.nextDouble() * 100));
			}
			List<Candidate> sorted = new ArrayList<>(list);
			Collections.sort(sorted, (a, b) -> a.distance < b.distance ? -1 : (a.distance > b.distance ? 1 : 0));
			NearestFirst.nearestFirst(list, c -> c.distance);
			if (size > 0) assertSame(sorted.get(0), list.get(0));
		}
	}
}

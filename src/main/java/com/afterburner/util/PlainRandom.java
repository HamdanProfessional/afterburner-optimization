package com.afterburner.util;

import java.util.Random;

public final class PlainRandom extends Random {
	private static final long MULTIPLIER = 0x5DEECE66DL;
	private static final long ADDEND = 0xBL;
	private static final long MASK = (1L << 48) - 1;

	private long state;

	public PlainRandom() {
		super();
	}

	public PlainRandom(long seed) {
		super(seed);
	}

	@Override
	public synchronized void setSeed(long seed) {
		super.setSeed(seed);
		state = (seed ^ MULTIPLIER) & MASK;
	}

	@Override
	protected int next(int bits) {
		long s = (state * MULTIPLIER + ADDEND) & MASK;
		state = s;
		return (int) (s >>> (48 - bits));
	}
}

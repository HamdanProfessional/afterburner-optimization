package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import com.afterburner.mixin.worldgen.XoroshiroFactoryAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

import java.util.concurrent.atomic.AtomicLong;

public final class PositionalRandoms {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.gradientCheck");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	private PositionalRandoms() {
	}

	public static boolean handles(PositionalRandomFactory factory) {
		return factory instanceof XoroshiroRandomSource.XoroshiroPositionalRandomFactory;
	}

	private static long firstLong(PositionalRandomFactory factory, int x, int y, int z) {
		XoroshiroFactoryAccessor seeds = (XoroshiroFactoryAccessor) factory;
		long lo = Mth.getSeed(x, y, z) ^ seeds.afterburner$seedLo();
		long hi = seeds.afterburner$seedHi();
		if ((lo | hi) == 0L) {
			lo = -7046029254386353131L;
			hi = 7640891576956012809L;
		}
		return Long.rotateLeft(lo + hi, 17) + lo;
	}

	public static float nextFloat(PositionalRandomFactory factory, int x, int y, int z) {
		float value = (float) (firstLong(factory, x, y, z) >>> 40) * 5.9604645E-8F;
		if (CHECK) check(factory.at(x, y, z).nextFloat() == value, x, y, z);
		return value;
	}

	public static double nextDouble(PositionalRandomFactory factory, int x, int y, int z) {
		double value = (double) (firstLong(factory, x, y, z) >>> 11) * 1.1102230246251565E-16;
		if (CHECK) check(Double.doubleToRawLongBits(factory.at(x, y, z).nextDouble()) == Double.doubleToRawLongBits(value), x, y, z);
		return value;
	}

	private static void check(boolean same, int x, int y, int z) {
		long n = CHECKED.incrementAndGet();
		if (!same) {
			DIFFERENT.incrementAndGet();
			Afterburner.LOGGER.warn("Gradient check: {} {} {} gave a different number", x, y, z);
		}
		if ((n & 0x3FFFF) == 0) Afterburner.LOGGER.info("Gradient check: {} numbers, {} different", n, DIFFERENT.get());
	}
}

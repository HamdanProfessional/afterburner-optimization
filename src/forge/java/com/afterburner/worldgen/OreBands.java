package com.afterburner.worldgen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.TilingMode;
import net.minecraft.world.level.levelgen.densityfunction.generator.ConstantFunction;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.RangeChoiceFunction;
import org.jspecify.annotations.Nullable;

public final class OreBands {
	public static final int ALIGN = 16;
	private static final int REACH = 2048;

	private OreBands() {
	}

	public record Band(int lo, int hi, float outside) {
	}

	public static @Nullable Band of(DensityFunction function) {
		if (!(unwrap(function) instanceof RangeChoiceFunction choice)) return null;
		if (!isHeight(unwrap(choice.input())) || !(unwrap(choice.whenOutOfRange()) instanceof ConstantFunction(float outside))) return null;
		float min = choice.minInclusive(), max = choice.maxExclusive();
		if (!(min >= -REACH && max <= REACH && min <= max)) return null;
		return new Band((int) Math.ceil(min), (int) Math.ceil(max), outside);
	}

	public static @Nullable Band union(java.util.List<Band> bands) {
		if (bands.isEmpty()) return null;
		int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
		for (Band band : bands) {
			lo = Math.min(lo, band.lo());
			hi = Math.max(hi, band.hi());
		}
		return new Band(lo, hi, 0F);
	}

	private static boolean isHeight(DensityFunction function) {
		if (!(function instanceof GradientFunction gradient)) return false;
		if (gradient.axis() != Direction.Axis.Y || gradient.tiling() != TilingMode.CLAMP_TO_EDGE) return false;
		int from = gradient.fromCoordinate(), to = gradient.toCoordinate();
		if (from == to || gradient.fromValue() != from || gradient.toValue() != to) return false;
		if ((gradient.toValue() - gradient.fromValue()) / (to - from) != 1.0F) return false;
		return Math.min(from, to) <= -REACH && Math.max(from, to) >= REACH;
	}

	private static DensityFunction unwrap(DensityFunction function) {
		while (function instanceof DensityFunctions.HolderHolder holder) function = holder.function().value();
		return function;
	}
}

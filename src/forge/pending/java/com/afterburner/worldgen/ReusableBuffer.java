package com.afterburner.worldgen;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;

public final class ReusableBuffer extends DensityBuffer {
	public ReusableBuffer(int capacity) {
		super(capacity);
	}

	public ReusableBuffer resize(int size) {
		if (size > values.length) throw new IllegalArgumentException("Buffer holds " + values.length + ", asked for " + size);
		this.size = size;
		return this;
	}

	public static ReusableBuffer fit(ReusableBuffer buffer, int size) {
		if (buffer == null || buffer.capacity() < size) buffer = new ReusableBuffer(Math.max(2048, (size + 511) & ~511));
		return buffer.resize(size);
	}
}

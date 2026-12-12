package com.afterburner.light;

import java.util.Arrays;
import net.minecraft.world.level.chunk.DataLayer;
import org.jspecify.annotations.Nullable;

public final class UniformLight {
	private static final byte[] FULL = new byte[2048];

	static {
		Arrays.fill(FULL, (byte) 0xFF);
	}

	private UniformLight() {
	}

	public static @Nullable DataLayer compact(@Nullable DataLayer layer) {
		if (layer == null || layer.isDefinitelyHomogenous()) return layer;
		byte[] data = layer.getData();
		return data[0] == (byte) 0xFF && Arrays.equals(data, FULL) ? new DataLayer(15) : layer;
	}
}

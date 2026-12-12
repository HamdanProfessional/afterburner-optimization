package com.afterburner.client.memory;

public final class ChunkBufferSizes {
	private static final long MB = 1 << 20;

	private ChunkBufferSizes() {
	}

	public static long heapSize(long vanillaSize, long reserved, long needed) {
		long size = Math.min(vanillaSize, Math.max(vanillaSize / 8, reserved / 4));
		long fit = needed + needed / 4 + MB;
		size = Math.max(size, fit);
		return (size + MB - 1) / MB * MB;
	}
}

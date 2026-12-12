package com.afterburner.worldgen;

public final class BiomeBuffers {
	private static final ThreadLocal<BiomeBuffers> OF_THREAD = ThreadLocal.withInitial(BiomeBuffers::new);

	public final ReusableBuffer[] buffers = new ReusableBuffer[6];
	public volatile Object owner;

	private BiomeBuffers() {
	}

	public static BiomeBuffers take(int size, Object owner) {
		BiomeBuffers set = OF_THREAD.get();
		set.owner = owner;
		for (int i = 0; i < 6; i++) set.buffers[i] = ReusableBuffer.fit(set.buffers[i], size);
		return set;
	}
}

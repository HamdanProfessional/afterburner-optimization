package com.afterburner.worldgen;

import java.util.ArrayList;
import java.util.List;

public final class OreScratch {
	private static final ThreadLocal<OreScratch> OF_THREAD = ThreadLocal.withInitial(OreScratch::new);

	private final List<ReusableBuffer> buffers = new ArrayList<>(4);
	private int used;
	private boolean open;

	private OreScratch() {
	}

	public static boolean open() {
		OreScratch scratch = OF_THREAD.get();
		if (scratch.open) return false;
		scratch.open = true;
		scratch.used = 0;
		return true;
	}

	public static void close() {
		OreScratch scratch = OF_THREAD.get();
		scratch.open = false;
		scratch.used = 0;
	}

	public static ReusableBuffer take(int size) {
		OreScratch scratch = OF_THREAD.get();
		if (!scratch.open) return new ReusableBuffer(Math.max(size, 1)).resize(size);
		if (scratch.used == scratch.buffers.size()) scratch.buffers.add(null);
		ReusableBuffer buffer = ReusableBuffer.fit(scratch.buffers.get(scratch.used), size);
		scratch.buffers.set(scratch.used++, buffer);
		return buffer;
	}
}

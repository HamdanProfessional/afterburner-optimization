package com.afterburner.memory;

public final class ReencodeBuffers {
	private static final ThreadLocal<ReencodeBuffers> BUFFERS = ThreadLocal.withInitial(ReencodeBuffers::new);

	public int[] ids = new int[4096];
	public final int[] newIds = new int[256];

	private ReencodeBuffers() {
	}

	public static ReencodeBuffers get() {
		return BUFFERS.get();
	}
}

package com.afterburner.client.texture;

import java.io.IOException;
import java.io.InputStream;

public final class PngHeader {
	private static final int[] SIGNATURE = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

	private PngHeader() {
	}

	public static long size(InputStream in) throws IOException {
		byte[] head = in.readNBytes(24);
		if (head.length < 24) return -1;
		for (int i = 0; i < 8; i++) if ((head[i] & 255) != SIGNATURE[i]) return -1;
		if (head[12] != 'I' || head[13] != 'H' || head[14] != 'D' || head[15] != 'R') return -1;
		long w = (head[16] & 255L) << 24 | (head[17] & 255L) << 16 | (head[18] & 255L) << 8 | head[19] & 255L;
		long h = (head[20] & 255L) << 24 | (head[21] & 255L) << 16 | (head[22] & 255L) << 8 | head[23] & 255L;
		if (w <= 0 || h <= 0 || w > 1 << 20 || h > 1 << 20) return -1;
		return w << 32 | h;
	}
}

package com.afterburner.client.render;

import java.lang.ref.WeakReference;

public final class RainColumns {
	private static final int MASK = 63;
	private static final int HEIGHT = 1, PRECIP = 2, LIGHT = 4;

	private WeakReference<Object> level;
	private int cameraY, lightEpoch, blockEpoch;
	private final int[] kx = new int[4096], kz = new int[4096], height = new int[4096], lightY = new int[4096], light = new int[4096];
	private final byte[] precip = new byte[4096], have = new byte[4096];
	private boolean valid;

	public boolean prepare(Object level, int cameraY, int lightEpoch, int blockEpoch) {
		if (valid && this.level.get() == level && this.cameraY == cameraY && this.lightEpoch == lightEpoch && this.blockEpoch == blockEpoch) return false;
		this.level = new WeakReference<>(level);
		this.cameraY = cameraY;
		this.lightEpoch = lightEpoch;
		this.blockEpoch = blockEpoch;
		java.util.Arrays.fill(have, (byte) 0);
		valid = true;
		return true;
	}

	public int cameraY() {
		return cameraY;
	}

	public int slot(int x, int z) {
		int i = (z & MASK) << 6 | (x & MASK);
		if (have[i] != 0 && (kx[i] != x || kz[i] != z)) have[i] = 0;
		if (have[i] == 0) {
			kx[i] = x;
			kz[i] = z;
		}
		return i;
	}

	public boolean hasHeight(int i) {
		return (have[i] & HEIGHT) != 0;
	}

	public int height(int i) {
		return height[i];
	}

	public void putHeight(int i, int v) {
		height[i] = v;
		have[i] |= HEIGHT;
	}

	public boolean hasPrecip(int i) {
		return (have[i] & PRECIP) != 0;
	}

	public int precip(int i) {
		return precip[i];
	}

	public void putPrecip(int i, int ordinal) {
		precip[i] = (byte) ordinal;
		have[i] |= PRECIP;
	}

	public boolean hasLight(int i, int y) {
		return (have[i] & LIGHT) != 0 && lightY[i] == y;
	}

	public int light(int i) {
		return light[i];
	}

	public void putLight(int i, int y, int v) {
		lightY[i] = y;
		light[i] = v;
		have[i] |= LIGHT;
	}
}

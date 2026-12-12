package com.afterburner.worldgen;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

import java.util.function.IntPredicate;

public final class FastNoise {
	public static final int[] GX = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
	public static final int[] GY = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
	public static final int[] GZ = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};

	public static final class Scratch {
		public int sizeY;
		public int[] floorY = new int[64];
		public float[] alphaY = new float[64];
		public float[] cornerY = new float[64];
		private int[] runStart = new int[65];
		private int[] runFloorY = new int[64];
		private int[] colFloorX = new int[32];
		private int[] colBase = new int[32];
		private byte[] grads = new byte[32 * 8 * 8];

		public void size(int sizeY) {
			this.sizeY = sizeY;
			if (this.floorY.length < sizeY) {
				this.floorY = new int[sizeY];
				this.alphaY = new float[sizeY];
				this.cornerY = new float[sizeY];
				this.runStart = new int[sizeY + 1];
				this.runFloorY = new int[sizeY];
			}
		}
	}

	public static volatile int gradients;

	public static boolean gradients(int count, IntPredicate same) {
		boolean all = count == 16;
		for (int i = 0; all && i < 16; i++) all = same.test(i);
		gradients = all ? 1 : -1;
		return all;
	}

	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	private FastNoise() {
	}

	public static Scratch scratch(int sizeY) {
		Scratch s = SCRATCH.get();
		s.size(sizeY);
		return s;
	}

	public static void addColumns(Scratch s, byte[] perms, double offsetX, double offsetZ, DensityBuffer buffer, DensityVolume volume,
			double xzScale, float amplitude) {
		int sizeX = volume.sizeX();
		int sizeY = s.sizeY;
		int sizeZ = volume.sizeZ();
		int[] floorYs = s.floorY;
		float[] alphaYs = s.alphaY;
		float[] cornerYs = s.cornerY;
		int[] runStart = s.runStart;
		int[] runFloorY = s.runFloorY;
		int runs = 0;
		boolean flat = true;
		for (int y = 0; y < sizeY; y++) {
			if (y == 0 || floorYs[y] != floorYs[y - 1]) {
				runStart[runs] = y;
				runFloorY[runs++] = floorYs[y];
			}
			if (y > 0 && (Float.floatToRawIntBits(alphaYs[y]) != Float.floatToRawIntBits(alphaYs[0])
					|| Float.floatToRawIntBits(cornerYs[y]) != Float.floatToRawIntBits(cornerYs[0]))) {
				flat = false;
			}
		}
		runStart[runs] = sizeY;
		flat &= runs == 1;
		if (s.colFloorX.length < sizeX) {
			s.colFloorX = new int[sizeX];
			s.colBase = new int[sizeX];
		}
		int stride = runs * 8;
		if (s.grads.length < sizeX * stride) s.grads = new byte[sizeX * stride];
		int[] colFloorX = s.colFloorX;
		int[] colBase = s.colBase;
		byte[] grads = s.grads;
		int[] gx = GX;
		int[] gy = GY;
		int[] gz = GZ;
		boolean haveRow = false;
		int rowFloorZ = 0;
		int index = 0;
		for (int indexZ = 0; indexZ < sizeZ; indexZ++) {
			double z = wrap(volume.blockZ(indexZ) * xzScale) + offsetZ;
			int floorZ = Mth.floor(z);
			float relativeZ = (float) (z - floorZ);
			float alphaZ = Mth.smoothstep(relativeZ);
			boolean sameRow = haveRow && floorZ == rowFloorZ;
			for (int indexX = 0; indexX < sizeX; indexX++) {
				double x = wrap(volume.blockX(indexX) * xzScale) + offsetX;
				int floorX = Mth.floor(x);
				float relativeX = (float) (x - floorX);
				float alphaX = Mth.smoothstep(relativeX);
				if (!sameRow || colFloorX[indexX] != floorX) {
					sameRow = false;
					if (indexX > 0 && colFloorX[indexX - 1] == floorX) {
						colBase[indexX] = colBase[indexX - 1];
					} else {
						int base = indexX * stride;
						colBase[indexX] = base;
						int x0 = perms[floorX & 0xFF] & 0xFF;
						int x1 = perms[floorX + 1 & 0xFF] & 0xFF;
						for (int r = 0; r < runs; r++) {
							int floorY = runFloorY[r];
							int xy00 = perms[x0 + floorY & 0xFF] & 0xFF;
							int xy01 = perms[x0 + floorY + 1 & 0xFF] & 0xFF;
							int xy10 = perms[x1 + floorY & 0xFF] & 0xFF;
							int xy11 = perms[x1 + floorY + 1 & 0xFF] & 0xFF;
							int at = base + r * 8;
							grads[at] = (byte) (perms[xy00 + floorZ & 0xFF] & 15);
							grads[at + 1] = (byte) (perms[xy10 + floorZ & 0xFF] & 15);
							grads[at + 2] = (byte) (perms[xy01 + floorZ & 0xFF] & 15);
							grads[at + 3] = (byte) (perms[xy11 + floorZ & 0xFF] & 15);
							grads[at + 4] = (byte) (perms[xy00 + floorZ + 1 & 0xFF] & 15);
							grads[at + 5] = (byte) (perms[xy10 + floorZ + 1 & 0xFF] & 15);
							grads[at + 6] = (byte) (perms[xy01 + floorZ + 1 & 0xFF] & 15);
							grads[at + 7] = (byte) (perms[xy11 + floorZ + 1 & 0xFF] & 15);
						}
					}
					colFloorX[indexX] = floorX;
				}
				int base = colBase[indexX];
				for (int r = 0; r < runs; r++) {
					int at = base + r * 8;
					int h000 = grads[at];
					int h100 = grads[at + 1];
					int h010 = grads[at + 2];
					int h110 = grads[at + 3];
					int h001 = grads[at + 4];
					int h101 = grads[at + 5];
					int h011 = grads[at + 6];
					int h111 = grads[at + 7];
					float d000xz = gx[h000] * relativeX + gz[h000] * relativeZ;
					float g000y = gy[h000];
					float d100xz = gx[h100] * (relativeX - 1.0F) + gz[h100] * relativeZ;
					float g100y = gy[h100];
					float d010xz = gx[h010] * relativeX + gz[h010] * relativeZ;
					float g010y = gy[h010];
					float d110xz = gx[h110] * (relativeX - 1.0F) + gz[h110] * relativeZ;
					float g110y = gy[h110];
					float d001xz = gx[h001] * relativeX + gz[h001] * (relativeZ - 1.0F);
					float g001y = gy[h001];
					float d101xz = gx[h101] * (relativeX - 1.0F) + gz[h101] * (relativeZ - 1.0F);
					float g101y = gy[h101];
					float d011xz = gx[h011] * relativeX + gz[h011] * (relativeZ - 1.0F);
					float g011y = gy[h011];
					float d111xz = gx[h111] * (relativeX - 1.0F) + gz[h111] * (relativeZ - 1.0F);
					float g111y = gy[h111];
					int end = flat ? 1 : runStart[r + 1];
					for (int y = runStart[r]; y < end; y++) {
						float cornerY = cornerYs[y];
						float value = amplitude * Mth.lerp3(alphaX, alphaYs[y], alphaZ,
								d000xz + g000y * cornerY,
								d100xz + g100y * cornerY,
								d010xz + g010y * (cornerY - 1.0F),
								d110xz + g110y * (cornerY - 1.0F),
								d001xz + g001y * cornerY,
								d101xz + g101y * cornerY,
								d011xz + g011y * (cornerY - 1.0F),
								d111xz + g111y * (cornerY - 1.0F));
						if (flat) {
							for (int i = 0; i < sizeY; i++) buffer.addTo(index + i, value);
						} else {
							buffer.addTo(index + y, value);
						}
					}
				}
				index += sizeY;
			}
			rowFloorZ = floorZ;
			haveRow = true;
		}
	}

	public static double wrap(double x) {
		return x >= -HALF_ROUND_OFF && x < HALF_ROUND_OFF ? x : x - Math.floor(x / 3.3554432E7 + 0.5) * 3.3554432E7;
	}

	private static final double HALF_ROUND_OFF = Math.nextDown(1.6777216E7);

	public static final boolean CHECK = Boolean.getBoolean("afterburner.fastNoiseCheck");
	public static final ThreadLocal<boolean[]> VANILLA = ThreadLocal.withInitial(() -> new boolean[1]);
	private static final java.util.concurrent.atomic.AtomicLong FILLS = new java.util.concurrent.atomic.AtomicLong(), VALUES = new java.util.concurrent.atomic.AtomicLong(),
			WRONG = new java.util.concurrent.atomic.AtomicLong();

	public static DensityBuffer copy(DensityBuffer buffer) {
		DensityBuffer copy = DensityBuffer.createUnpooled(buffer.size());
		copy.copyFrom(buffer);
		return copy;
	}

	public static void compare(DensityBuffer fast, DensityBuffer vanilla) {
		int wrong = 0;
		for (int i = 0; i < fast.size(); i++) {
			if (Float.floatToRawIntBits(fast.get(i)) != Float.floatToRawIntBits(vanilla.get(i))) wrong++;
		}
		long fills = FILLS.incrementAndGet();
		VALUES.addAndGet(fast.size());
		long total = WRONG.addAndGet(wrong);
		if (wrong > 0 || fills % 20000 == 0) {
			org.slf4j.LoggerFactory.getLogger("afterburner").info("[Afterburner] fast noise check: {} fills, {} values, {} not the same bits (this fill {})", fills, VALUES.get(), total, wrong);
		}
	}
}

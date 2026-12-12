package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

import java.util.concurrent.atomic.AtomicLong;

public final class CellLerp {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkInterpolation");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	private static final ThreadLocal<ReusableBuffer[]> SPARE = ThreadLocal.withInitial(() -> new ReusableBuffer[1]);

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-interpolation-check"));
	}

	private CellLerp() {
	}

	public static void fill(DensityBuffer outputBuffer, DensityVolume outputVolume, int cellOutputX, int cellOutputY, int cellOutputZ,
			int cellSizeXz, int cellSizeY, float cellSizeXzInv, float cellSizeYInv,
			float v000, float v100, float v010, float v110, float v001, float v101, float v011, float v111) {
		int x0 = Math.max(0, -cellOutputX);
		int y0 = Math.max(0, -cellOutputY);
		int z0 = Math.max(0, -cellOutputZ);
		int x1 = Math.min(cellSizeXz, outputVolume.sizeX() - cellOutputX) - 1;
		int y1 = Math.min(cellSizeY, outputVolume.sizeY() - cellOutputY) - 1;
		int z1 = Math.min(cellSizeXz, outputVolume.sizeZ() - cellOutputZ) - 1;
		int columnStride = outputVolume.sizeY();

		for (int z = z0; z <= z1; z++) {
			int outputZ = cellOutputZ + z;
			float alphaZ = z * cellSizeXzInv;
			float v00_ = Mth.lerp(alphaZ, v000, v001);
			float v01_ = Mth.lerp(alphaZ, v010, v011);
			float v10_ = Mth.lerp(alphaZ, v100, v101);
			float v11_ = Mth.lerp(alphaZ, v110, v111);

			int x = x0;
			for (; x + 3 <= x1; x += 4) {
				float alphaX0 = x * cellSizeXzInv;
				float alphaX1 = (x + 1) * cellSizeXzInv;
				float alphaX2 = (x + 2) * cellSizeXzInv;
				float alphaX3 = (x + 3) * cellSizeXzInv;
				float low0 = Mth.lerp(alphaX0, v00_, v10_);
				float low1 = Mth.lerp(alphaX1, v00_, v10_);
				float low2 = Mth.lerp(alphaX2, v00_, v10_);
				float low3 = Mth.lerp(alphaX3, v00_, v10_);
				float high0 = Mth.lerp(alphaX0, v01_, v11_);
				float high1 = Mth.lerp(alphaX1, v01_, v11_);
				float high2 = Mth.lerp(alphaX2, v01_, v11_);
				float high3 = Mth.lerp(alphaX3, v01_, v11_);
				float step0 = (high0 - low0) * cellSizeYInv;
				float step1 = (high1 - low1) * cellSizeYInv;
				float step2 = (high2 - low2) * cellSizeYInv;
				float step3 = (high3 - low3) * cellSizeYInv;
				float value0 = low0 + step0 * y0;
				float value1 = low1 + step1 * y0;
				float value2 = low2 + step2 * y0;
				float value3 = low3 + step3 * y0;
				int index0 = outputVolume.indexUnchecked(cellOutputX + x, cellOutputY + y0, outputZ);
				int index1 = index0 + columnStride;
				int index2 = index1 + columnStride;
				int index3 = index2 + columnStride;

				for (int y = y0; y <= y1; y++) {
					outputBuffer.set(index0++, value0);
					outputBuffer.set(index1++, value1);
					outputBuffer.set(index2++, value2);
					outputBuffer.set(index3++, value3);
					value0 += step0;
					value1 += step1;
					value2 += step2;
					value3 += step3;
				}
			}

			for (; x <= x1; x++) {
				int outputX = cellOutputX + x;
				float alphaX = x * cellSizeXzInv;
				float v_0_ = Mth.lerp(alphaX, v00_, v10_);
				float v_1_ = Mth.lerp(alphaX, v01_, v11_);
				float valueStep = (v_1_ - v_0_) * cellSizeYInv;
				float value = v_0_ + valueStep * y0;
				int outputIndex = outputVolume.indexUnchecked(outputX, cellOutputY + y0, outputZ);

				for (int y = y0; y <= y1; y++) {
					outputBuffer.set(outputIndex++, value);
					value += valueStep;
				}
			}
		}
	}

	public static DensityBuffer spare(DensityBuffer outputBuffer) {
		ReusableBuffer[] holder = SPARE.get();
		ReusableBuffer spare = ReusableBuffer.fit(holder[0], outputBuffer.size());
		holder[0] = spare;
		return spare;
	}

	public static void compare(DensityBuffer ours, DensityBuffer vanilla, DensityVolume outputVolume, int cellOutputX, int cellOutputY,
			int cellOutputZ, int cellSizeXz, int cellSizeY) {
		int x0 = Math.max(0, -cellOutputX);
		int y0 = Math.max(0, -cellOutputY);
		int z0 = Math.max(0, -cellOutputZ);
		int x1 = Math.min(cellSizeXz, outputVolume.sizeX() - cellOutputX) - 1;
		int y1 = Math.min(cellSizeY, outputVolume.sizeY() - cellOutputY) - 1;
		int z1 = Math.min(cellSizeXz, outputVolume.sizeZ() - cellOutputZ) - 1;
		long checked = 0, different = 0;
		for (int z = z0; z <= z1; z++) {
			for (int x = x0; x <= x1; x++) {
				for (int y = y0; y <= y1; y++) {
					int index = outputVolume.indexUnchecked(cellOutputX + x, cellOutputY + y, cellOutputZ + z);
					checked++;
					if (Float.floatToRawIntBits(ours.get(index)) != Float.floatToRawIntBits(vanilla.get(index))) {
						different++;
						if (DIFFERENT.get() + different <= 5) {
							Afterburner.LOGGER.warn("Interpolation check: at {} got {}, vanilla {}", index, ours.get(index), vanilla.get(index));
						}
					}
				}
			}
		}
		long total = CHECKED.addAndGet(checked);
		if (different > 0) DIFFERENT.addAndGet(different);
		if (different > 0 || Long.bitCount(total >> 24) == 1 && total >> 24 != (total - checked) >> 24) {
			Afterburner.LOGGER.info("[Afterburner] {}", summary());
		}
	}

	public static String summary() {
		return "interpolation check: " + String.format("%,d", CHECKED.get()) + " values compared, " + DIFFERENT.get() + " different";
	}
}

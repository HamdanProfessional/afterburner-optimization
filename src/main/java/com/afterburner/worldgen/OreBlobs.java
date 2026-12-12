package com.afterburner.worldgen;

import com.afterburner.Afterburner;

import java.util.concurrent.atomic.AtomicLong;

public final class OreBlobs {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkOreBlobs");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	private static final ThreadLocal<OreBlobs> OF_THREAD = ThreadLocal.withInitial(OreBlobs::new);

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-ore-blob-check"));
	}

	public double[] x = new double[16], y = new double[16], z = new double[16];
	private boolean inUse;

	private OreBlobs() {
	}

	public static OreBlobs open() {
		OreBlobs own = OF_THREAD.get();
		OreBlobs blobs = own.inUse ? new OreBlobs() : own;
		blobs.inUse = true;
		return blobs;
	}

	public void close() {
		inUse = false;
	}

	public static double[] squares(double[] out, int min, int max, double center, double radius) {
		int count = max - min + 1;
		if (out.length < count) out = new double[Math.max(count, out.length * 2)];
		for (int v = min; v <= max; v++) {
			double d = (v + 0.5 - center) / radius;
			out[v - min] = d * d;
		}
		return out;
	}

	public static void compare(OreBlobs blobs, double xx, double yy, double zz, double r, int xMin, int xMax, int yMin, int yMax, int zMin,
			int zMax) {
		long checked = 0, different = 0;
		for (int x = xMin; x <= xMax; x++) {
			double xd = (x + 0.5 - xx) / r;
			double xSq = blobs.x[x - xMin];
			for (int y = yMin; y <= yMax; y++) {
				double yd = (y + 0.5 - yy) / r;
				double xySq = xSq + blobs.y[y - yMin];
				for (int z = zMin; z <= zMax; z++) {
					double zd = (z + 0.5 - zz) / r;
					boolean vanilla = xd * xd < 1.0 && xd * xd + yd * yd < 1.0 && xd * xd + yd * yd + zd * zd < 1.0;
					boolean ours = xSq < 1.0 && xySq < 1.0 && xySq + blobs.z[z - zMin] < 1.0;
					checked++;
					if (vanilla != ours) {
						different++;
						if (DIFFERENT.get() + different <= 5) {
							Afterburner.LOGGER.warn("Ore blob check: block {} {} {} of blob at {} {} {} radius {}: vanilla {}, ours {}", x, y, z, xx, yy, zz,
									r, vanilla, ours);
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
		return "ore blob check: " + String.format("%,d", CHECKED.get()) + " blocks compared, " + DIFFERENT.get() + " different";
	}
}

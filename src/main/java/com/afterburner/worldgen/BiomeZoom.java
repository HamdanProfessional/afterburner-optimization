package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.mixin.worldgen.BiomeManagerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.LinearCongruentialGenerator;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public final class BiomeZoom {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.surfaceCheck");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	public static final boolean CHECK_CACHE = Boolean.getBoolean("afterburner.checkBiomeZoom");
	private static final AtomicLong CACHE_CHECKED = new AtomicLong(), CACHE_DIFFERENT = new AtomicLong();

	private static final int XZ = 6, Y_OFF = 64, Y_N = 160, PRESENT = 1 << 30;
	private static final double[] FIDDLE = new double[1024];

	static {
		for (int i = 0; i < 1024; i++) FIDDLE[i] = (i / 1024.0 - 0.5) * 0.9;
	}

	public interface Receiver {
		void afterburner$setBiomeManager(BiomeManager manager);

		BiomeZoom afterburner$zoom();
	}

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-surface-check"));
		if (CHECK_CACHE) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(cacheSummary()), "afterburner-biomezoom-check"));
	}

	private final boolean cached = Features.BIOME_ZOOM_CACHE.active();
	private int[] table;
	private int baseX, baseZ;
	private boolean haveBase;
	private int lastX, lastY, lastZ;
	private boolean haveLast;

	private final BiomeManager manager;
	private final long seed;
	private final BiomeManager.NoiseBiomeSource source;
	private int parentX, parentZ, parentY;
	private boolean have;
	private final double[] fiddle = new double[24];

	public BiomeZoom(BiomeManager manager) {
		this.manager = manager;
		BiomeManagerAccessor access = (BiomeManagerAccessor) manager;
		this.seed = access.afterburner$zoomSeed();
		this.source = access.afterburner$source();
	}

	public final class At implements Supplier<Holder<Biome>> {
		private int x, y, z;
		private Holder<Biome> found;

		public At at(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.found = null;
			return this;
		}

		@Override
		public Holder<Biome> get() {
			Holder<Biome> biome = found;
			if (biome == null) found = biome = BiomeZoom.this.get(x, y, z);
			return biome;
		}
	}

	private final At supplier = new At();

	public Supplier<Holder<Biome>> supplierAt(int x, int y, int z) {
		return supplier.at(x, y, z);
	}

	public Holder<Biome> get(int x, int y, int z) {
		Holder<Biome> found = find(x, y, z);
		if (CHECK) {
			long done = CHECKED.incrementAndGet();
			if (done == 1 || done % 500000 == 0) Afterburner.LOGGER.info("[Afterburner] {}", summary());
			Holder<Biome> vanilla = manager.getBiome(new BlockPos(x, y, z));
			if (vanilla != found && DIFFERENT.incrementAndGet() <= 5) {
				Afterburner.LOGGER.warn("Surface biome check: at {} {} {} got {}, vanilla {}", x, y, z, found, vanilla);
			}
		}
		if (CHECK_CACHE) {
			long done = CACHE_CHECKED.incrementAndGet();
			if (done == 1 || done % 5000000 == 0) Afterburner.LOGGER.info("[Afterburner] {}", cacheSummary());
			Holder<Biome> vanilla = manager.getBiome(new BlockPos(x, y, z));
			if (vanilla != found && CACHE_DIFFERENT.incrementAndGet() <= 5) {
				Afterburner.LOGGER.warn("Biome zoom check: at {} {} {} got {}, vanilla {}", x, y, z, found, vanilla);
			}
		}
		return found;
	}

	private Holder<Biome> find(int x, int y, int z) {
		int absX = x - 2;
		int absY = y - 2;
		int absZ = z - 2;
		int px = absX >> 2;
		int py = absY >> 2;
		int pz = absZ >> 2;
		double fractX = (absX & 3) / 4.0;
		double fractY = (absY & 3) / 4.0;
		double fractZ = (absZ & 3) / 4.0;
		prepare(px, py, pz);

		int minI = 0;
		double minDistance = Double.POSITIVE_INFINITY;
		for (int i = 0; i < 8; i++) {
			double distanceX = (i & 4) == 0 ? fractX : fractX - 1.0;
			double distanceY = (i & 2) == 0 ? fractY : fractY - 1.0;
			double distanceZ = (i & 1) == 0 ? fractZ : fractZ - 1.0;
			int at = i * 3;
			double dz = distanceZ + fiddle[at + 2];
			double dy = distanceY + fiddle[at + 1];
			double dx = distanceX + fiddle[at];
			double next = dz * dz + dy * dy + dx * dx;
			if (minDistance > next) {
				minI = i;
				minDistance = next;
			}
		}
		int biomeX = (minI & 4) == 0 ? px : px + 1;
		int biomeY = (minI & 2) == 0 ? py : py + 1;
		int biomeZ = (minI & 1) == 0 ? pz : pz + 1;
		return source.getNoiseBiome(biomeX, biomeY, biomeZ);
	}

	private void prepare(int px, int py, int pz) {
		if (cached && prepareTable(px, py, pz)) return;
		if (!have || px != parentX || pz != parentZ) {
			parentX = px;
			parentZ = pz;
			parentY = py;
			have = true;
			for (int i = 0; i < 8; i++) corner(i, px, py, pz);
		} else if (py != parentY) {
			if (py == parentY - 1) {
				for (int i = 0; i < 8; i++) {
					if ((i & 2) == 0) System.arraycopy(fiddle, i * 3, fiddle, (i + 2) * 3, 3);
				}
				parentY = py;
				for (int i = 0; i < 8; i++) {
					if ((i & 2) == 0) corner(i, px, py, pz);
				}
			} else {
				parentY = py;
				for (int i = 0; i < 8; i++) corner(i, px, py, pz);
			}
		}
	}

	private boolean prepareTable(int px, int py, int pz) {
		if (haveLast && px == lastX && py == lastY && pz == lastZ) return true;
		if (!haveBase) {
			baseX = px;
			baseZ = pz;
			haveBase = true;
			table = new int[XZ * XZ * Y_N];
		}
		int dx = px - baseX, dz = pz - baseZ, dy = py + Y_OFF;
		if (dx < 0 || dx > XZ - 2 || dz < 0 || dz > XZ - 2 || dy < 0 || dy > Y_N - 2) {
			haveLast = false;
			return false;
		}
		int[] t = table;
		int base = (dx * XZ + dz) * Y_N + dy;
		for (int i = 0; i < 8; i++) {
			int at = base + ((i & 4) == 0 ? 0 : XZ * Y_N) + ((i & 1) == 0 ? 0 : Y_N) + ((i & 2) == 0 ? 0 : 1);
			int v = t[at];
			if (v == 0) {
				int cornerX = (i & 4) == 0 ? px : px + 1;
				int cornerY = (i & 2) == 0 ? py : py + 1;
				int cornerZ = (i & 1) == 0 ? pz : pz + 1;
				v = pack(cornerX, cornerY, cornerZ);
				t[at] = v;
			}
			int o = i * 3;
			fiddle[o] = FIDDLE[(v >> 20) & 1023];
			fiddle[o + 1] = FIDDLE[(v >> 10) & 1023];
			fiddle[o + 2] = FIDDLE[v & 1023];
		}
		lastX = px;
		lastY = py;
		lastZ = pz;
		haveLast = true;
		have = false;
		return true;
	}

	private int pack(int cornerX, int cornerY, int cornerZ) {
		long rval = seed;
		rval = LinearCongruentialGenerator.next(rval, cornerX);
		rval = LinearCongruentialGenerator.next(rval, cornerY);
		rval = LinearCongruentialGenerator.next(rval, cornerZ);
		rval = LinearCongruentialGenerator.next(rval, cornerX);
		rval = LinearCongruentialGenerator.next(rval, cornerY);
		rval = LinearCongruentialGenerator.next(rval, cornerZ);
		int a = Math.floorMod(rval >> 24, 1024);
		rval = LinearCongruentialGenerator.next(rval, seed);
		int b = Math.floorMod(rval >> 24, 1024);
		rval = LinearCongruentialGenerator.next(rval, seed);
		int c = Math.floorMod(rval >> 24, 1024);
		return PRESENT | (a << 20) | (b << 10) | c;
	}

	private void corner(int i, int px, int py, int pz) {
		int cornerX = (i & 4) == 0 ? px : px + 1;
		int cornerY = (i & 2) == 0 ? py : py + 1;
		int cornerZ = (i & 1) == 0 ? pz : pz + 1;
		long rval = seed;
		rval = LinearCongruentialGenerator.next(rval, cornerX);
		rval = LinearCongruentialGenerator.next(rval, cornerY);
		rval = LinearCongruentialGenerator.next(rval, cornerZ);
		rval = LinearCongruentialGenerator.next(rval, cornerX);
		rval = LinearCongruentialGenerator.next(rval, cornerY);
		rval = LinearCongruentialGenerator.next(rval, cornerZ);
		int at = i * 3;
		fiddle[at] = fiddleOf(rval);
		rval = LinearCongruentialGenerator.next(rval, seed);
		fiddle[at + 1] = fiddleOf(rval);
		rval = LinearCongruentialGenerator.next(rval, seed);
		fiddle[at + 2] = fiddleOf(rval);
	}

	private static double fiddleOf(long rval) {
		double uniform = Math.floorMod(rval >> 24, 1024) / 1024.0;
		return (uniform - 0.5) * 0.9;
	}

	public static String cacheSummary() {
		return "biome zoom check: " + String.format("%,d", CACHE_CHECKED.get()) + " compared, " + CACHE_DIFFERENT.get() + " different";
	}

	public static String summary() {
		return "surface biome check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different";
	}
}

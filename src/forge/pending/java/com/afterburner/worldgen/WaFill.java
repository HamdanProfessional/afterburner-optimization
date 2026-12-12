package com.afterburner.worldgen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WaFill {
	private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner");
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkFill");
	public static final boolean TIMES = Boolean.getBoolean("afterburner.fillTimes");
	public static final boolean READY;
	private static final AtomicLong TIME_NS = new AtomicLong(), TIME_CHUNKS = new AtomicLong();
	private static final VarHandle DATA;
	private static final MethodHandle STORAGE, PALETTE;
	private static final AtomicLong CHUNKS = new AtomicLong(), SECTIONS = new AtomicLong(), DIFFERENT = new AtomicLong();

	static {
		VarHandle data = null;
		MethodHandle storage = null, palette = null;
		try {
			Class<?> dataClass = Class.forName("net.minecraft.world.level.chunk.PalettedContainer$Data");
			MethodHandles.Lookup own = MethodHandles.privateLookupIn(PalettedContainer.class, MethodHandles.lookup());
			data = own.findVarHandle(PalettedContainer.class, "data", dataClass);
			MethodHandles.Lookup inner = MethodHandles.privateLookupIn(dataClass, MethodHandles.lookup());
			storage = inner.findVirtual(dataClass, "storage", MethodType.methodType(BitStorage.class)).asType(MethodType.methodType(BitStorage.class, Object.class));
			palette = inner.findVirtual(dataClass, "palette", MethodType.methodType(Palette.class)).asType(MethodType.methodType(Palette.class, Object.class));
		} catch (Throwable t) {
			LOGGER.warn("Afterburner: faster terrain fill is off, the palette container could not be opened: {}", t.toString());
			data = null;
		}
		DATA = data;
		STORAGE = storage;
		PALETTE = palette;
		READY = data != null && !Boolean.getBoolean("afterburner.fillVanilla");
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-fill-check"));
		if (TIMES) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write("fill times: " + TIME_CHUNKS.get() + " chunks, "
					+ String.format("%.1f", TIME_NS.get() / 1e6) + " ms worker CPU, " + String.format("%.1f", TIME_NS.get() / 1e3 / Math.max(1, TIME_CHUNKS.get()))
					+ " us per chunk"), "afterburner-fill-times"));
		}
	}

	private WaFill() {
	}

	public static long cpuNow() {
		return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
	}

	public static void addTime(long startNs) {
		TIME_NS.addAndGet(cpuNow() - startNs);
		TIME_CHUNKS.incrementAndGet();
	}

	public static Object data(PalettedContainer<BlockState> container) {
		return DATA.get(container);
	}

	@SuppressWarnings("unchecked")
	public static Palette<BlockState> palette(Object data) {
		try {
			return (Palette<BlockState>) PALETTE.invokeExact(data);
		} catch (Throwable t) {
			throw new IllegalStateException(t);
		}
	}

	public static BitStorage storage(Object data) {
		try {
			return (BitStorage) STORAGE.invokeExact(data);
		} catch (Throwable t) {
			throw new IllegalStateException(t);
		}
	}

	public static String summary() {
		return "fill check: " + String.format("%,d", CHUNKS.get()) + " chunks, " + String.format("%,d", SECTIONS.get()) + " sections compared, "
				+ DIFFERENT.get() + " different";
	}

	public static String compareSections(int index, LevelChunkSection vanilla, LevelChunkSection fast) {
		SECTIONS.incrementAndGet();
		List<BlockState> a = new ArrayList<>(), b = new ArrayList<>();
		vanilla.getStates().forEachInPalette(a::add);
		fast.getStates().forEachInPalette(b::add);
		if (!a.equals(b)) return "section " + index + ": palette order " + a + " vs " + b;
		if (vanilla.getStates().bitsPerEntry() != fast.getStates().bitsPerEntry()) return "section " + index + ": bits per entry";
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					if (vanilla.getBlockState(x, y, z) != fast.getBlockState(x, y, z)) {
						return "section " + index + ": block (" + x + "," + y + "," + z + ") " + vanilla.getBlockState(x, y, z) + " vs " + fast.getBlockState(x, y, z);
					}
				}
			}
		}
		int[] ca = ((WaSection) vanilla).afterburner$counts(), cb = ((WaSection) fast).afterburner$counts();
		if (!Arrays.equals(ca, cb)) return "section " + index + ": counts " + Arrays.toString(ca) + " vs " + Arrays.toString(cb);
		return null;
	}

	public static void chunkDone(String chunk, String difference) {
		long n = CHUNKS.incrementAndGet();
		if (difference != null && DIFFERENT.incrementAndGet() == 1) LOGGER.error("Afterburner fill check: first difference in chunk {}: {}", chunk, difference);
		if (n % 1000 == 0) LOGGER.info("Afterburner {}", summary());
	}
}

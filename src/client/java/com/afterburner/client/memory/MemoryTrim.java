package com.afterburner.client.memory;

import com.afterburner.Afterburner;
import com.afterburner.Mobile;
import com.afterburner.client.render.Probe;
import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.VMOption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;

public final class MemoryTrim {
	private static final long IDLE_NANOS = Mobile.ACTIVE ? 3_000_000_000L : 10_000_000_000L;
	private static final long MIN_HELD = (Mobile.ACTIVE ? 256L : 512L) << 20;

	private static HotSpotDiagnosticMXBean vm;
	private static long idleSince = -1;
	private static boolean trimmed;

	private MemoryTrim() {
	}

	public static void init() {
		boolean g1 = false;
		for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) g1 |= gc.getName().startsWith("G1");
		if (!g1) {
			Afterburner.LOGGER.info("Memory trim off: the game doesn't use the G1 garbage collector");
			return;
		}
		HotSpotDiagnosticMXBean bean = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
		if (bean.getVMOption("MinHeapFreeRatio").getOrigin() != VMOption.Origin.DEFAULT
				|| bean.getVMOption("MaxHeapFreeRatio").getOrigin() != VMOption.Origin.DEFAULT) {
			Afterburner.LOGGER.info("Memory trim off: MinHeapFreeRatio/MaxHeapFreeRatio were set by hand");
			return;
		}
		vm = bean;
	}

	public static void onFrame(Minecraft mc) {
		if (vm == null || Probe.get().busy()) return;
		boolean idle = !mc.isWindowActive() || mc.isPaused() && mc.gui.screen() instanceof PauseScreen;
		if (!idle) {
			idleSince = -1;
			trimmed = false;
			return;
		}
		long now = System.nanoTime();
		if (idleSince < 0) idleSince = now;
		if (trimmed || now - idleSince < IDLE_NANOS) return;
		trimmed = true;
		MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
		if (heap.getCommitted() < MIN_HELD) return;
		trim(heap);
	}

	private static void trim(MemoryUsage before) {
		String min = vm.getVMOption("MinHeapFreeRatio").getValue(), max = vm.getVMOption("MaxHeapFreeRatio").getValue();
		long t0 = System.nanoTime();
		try {
			vm.setVMOption("MinHeapFreeRatio", "10");
			vm.setVMOption("MaxHeapFreeRatio", "30");
			System.gc();
		} catch (RuntimeException e) {
			Afterburner.LOGGER.warn("Memory trim failed", e);
		} finally {
			vm.setVMOption("MaxHeapFreeRatio", max);
			vm.setVMOption("MinHeapFreeRatio", min);
		}
		MemoryUsage after = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
		Afterburner.LOGGER.info("Memory trim: game idle, Java memory {} -> {} MB ({} MB in use), took {} ms", before.getCommitted() >> 20,
				after.getCommitted() >> 20, after.getUsed() >> 20, (System.nanoTime() - t0) / 1_000_000);
	}
}

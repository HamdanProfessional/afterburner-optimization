package com.afterburner.client;

import com.afterburner.Afterburner;
import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.VMOption;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.Display;

public final class MemoryTrim {
	private static final long IDLE_NANOS = 10_000_000_000L;
	private static final long RETRIM_NANOS = 60_000_000_000L;
	private static final long MIN_HELD = 512L << 20;
	private static final long MIN_ABOVE_FLOOR = 256L << 20;

	private final HotSpotDiagnosticMXBean vm;
	private final long floor;
	private long idleSince = -1;
	private boolean trimmed;
	private boolean toldFloor;
	private long lastTrim;
	private long heldAfter;

	private MemoryTrim(HotSpotDiagnosticMXBean vm, long floor) {
		this.vm = vm;
		this.floor = floor;
	}

	public static MemoryTrim create() {
		boolean g1 = false;
		for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) g1 |= gc.getName().startsWith("G1");
		if (!g1) {
			Afterburner.LOGGER.info("Memory trim off: the game doesn't use the G1 garbage collector");
			return null;
		}
		try {
			HotSpotDiagnosticMXBean bean = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
			VMOption min = bean.getVMOption("MinHeapFreeRatio"), max = bean.getVMOption("MaxHeapFreeRatio");
			if (min.getOrigin() != VMOption.Origin.DEFAULT || max.getOrigin() != VMOption.Origin.DEFAULT) {
				Afterburner.LOGGER.info("Memory trim off: MinHeapFreeRatio/MaxHeapFreeRatio were set by hand");
				return null;
			}
			if (!min.isWriteable() || !max.isWriteable()) {
				Afterburner.LOGGER.info("Memory trim off: this Java can't change MinHeapFreeRatio/MaxHeapFreeRatio while running");
				return null;
			}
			VMOption start = bean.getVMOption("InitialHeapSize");
			boolean setByHand = start.getOrigin() != VMOption.Origin.DEFAULT && start.getOrigin() != VMOption.Origin.ERGONOMIC;
			return new MemoryTrim(bean, setByHand ? Long.parseLong(start.getValue()) : 0L);
		} catch (RuntimeException e) {
			Afterburner.LOGGER.info("Memory trim off: {}", e.toString());
			return null;
		}
	}

	@SubscribeEvent
	public void onTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		Minecraft mc = Minecraft.getMinecraft();
		boolean idle = !Display.isActive() || mc.isGamePaused() && mc.currentScreen instanceof GuiIngameMenu;
		if (!idle) {
			idleSince = -1;
			trimmed = false;
			return;
		}
		long now = System.nanoTime();
		if (idleSince < 0) idleSince = now;
		if (now - idleSince < IDLE_NANOS) return;
		if (trimmed) {
			if (now - lastTrim < RETRIM_NANOS) return;
			lastTrim = now;
			if (ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getCommitted() < heldAfter + MIN_ABOVE_FLOOR) return;
		}
		trimmed = true;
		lastTrim = now;
		MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
		heldAfter = heap.getCommitted();
		if (heap.getCommitted() < MIN_HELD) return;
		if (heap.getCommitted() - floor < MIN_ABOVE_FLOOR) {
			if (!toldFloor) {
				toldFloor = true;
				Afterburner.LOGGER.info("Memory trim skipped: the launcher starts Java with -Xms{}M, and Java keeps at least that much", floor >> 20);
			}
			return;
		}
		trim(heap);
	}

	private void trim(MemoryUsage before) {
		String min = vm.getVMOption("MinHeapFreeRatio").getValue(), max = vm.getVMOption("MaxHeapFreeRatio").getValue();
		long t0 = System.nanoTime();
		try {
			vm.setVMOption("MinHeapFreeRatio", "10");
			vm.setVMOption("MaxHeapFreeRatio", "30");
			System.gc();
		} catch (RuntimeException e) {
			Afterburner.LOGGER.warn("Memory trim failed", e);
		} finally {
			try {
				vm.setVMOption("MaxHeapFreeRatio", max);
				vm.setVMOption("MinHeapFreeRatio", min);
			} catch (RuntimeException e) {
				Afterburner.LOGGER.warn("Memory trim: couldn't put the heap ratios back", e);
			}
		}
		MemoryUsage after = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
		heldAfter = after.getCommitted();
		Afterburner.LOGGER.info("Memory trim: game idle, Java memory {} -> {} MB ({} MB in use), took {} ms", before.getCommitted() >> 20,
				after.getCommitted() >> 20, after.getUsed() >> 20, (System.nanoTime() - t0) / 1_000_000);
	}
}

package com.afterburner.client.render;

import com.afterburner.Afterburner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;

public final class SectionSnapshots {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkSectionCopy");
	static final int LIMIT = 2048;
	private static final Holder[] RING = new Holder[LIMIT];
	private static int next;
	private static final ConcurrentHashMap<BlockState, PalettedContainer<BlockState>> SINGLES = new ConcurrentHashMap<>();
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong(), REUSED = new AtomicLong(), MADE = new AtomicLong();

	public static BooleanSupplier onGameThread = () -> Minecraft.getInstance().isSameThread();

	public interface Copied {
		int afterburner$changes();

		Holder afterburner$holder();

		void afterburner$holder(Holder holder);
	}

	public static final class Holder {
		int changes;
		PalettedContainer<BlockState> copy;
	}

	private SectionSnapshots() {
	}

	public static PalettedContainer<BlockState> copyOf(PalettedContainer<BlockState> states) {
		if (!onGameThread.getAsBoolean()) return states.copy();
		if (states.bitsPerEntry() == 0) {
			PalettedContainer<BlockState> single = SINGLES.computeIfAbsent(states.get(0, 0, 0), s -> states.recreate());
			if (CHECK) check(states, single);
			return single;
		}
		Copied source = (Copied) states;
		int changes = source.afterburner$changes();
		Holder holder = source.afterburner$holder();
		if (holder != null && holder.copy != null && holder.changes == changes) {
			REUSED.incrementAndGet();
			if (CHECK) check(states, holder.copy);
			return holder.copy;
		}
		PalettedContainer<BlockState> copy = states.copy();
		MADE.incrementAndGet();
		if (holder == null) {
			holder = new Holder();
			source.afterburner$holder(holder);
		}
		if (holder.copy == null) {
			Holder old = RING[next];
			if (old != null) old.copy = null;
			RING[next] = holder;
			next = (next + 1) % LIMIT;
		}
		holder.changes = changes;
		holder.copy = copy;
		return copy;
	}

	private static void check(PalettedContainer<BlockState> live, PalettedContainer<BlockState> ours) {
		CHECKED.incrementAndGet();
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState a = live.get(x, y, z), b = ours.get(x, y, z);
					if (a != b) {
						if (DIFFERENT.incrementAndGet() <= 5) Afterburner.LOGGER.warn("Section copy check: at {} {} {} the copy has {}, the section {}", x, y, z, b, a);
						return;
					}
				}
			}
		}
	}

	public static String summary() {
		return "section copy check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different; "
				+ REUSED.get() + " copies reused, " + MADE.get() + " made";
	}
}

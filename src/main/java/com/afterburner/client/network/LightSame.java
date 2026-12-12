package com.afterburner.client.network;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class LightSame {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkLightSame");
	public static final AtomicLong SECTIONS = new AtomicLong(), SAME = new AtomicLong();

	static {
		if (CHECK) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> org.slf4j.LoggerFactory.getLogger("afterburner").info(
					"lightSame check final: {} light sections received, {} equal to the stored layer ({} neighbour rebuild marks that could be skipped)",
					SECTIONS.get(), SAME.get(), SAME.get() * 27)));
		}
	}

	private LightSame() {
	}

	public static boolean same(LevelLightEngine engine, LightLayer layer, SectionPos pos, @Nullable DataLayer data) {
		SECTIONS.incrementAndGet();
		DataLayer stored = engine.getLayerListener(layer).getDataLayerData(pos);
		if (stored == null || data == null) return false;
		boolean same = Arrays.equals(stored.copy().getData(), data.copy().getData());
		if (same) SAME.incrementAndGet();
		return same;
	}
}

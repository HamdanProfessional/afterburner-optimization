package com.afterburner.client.perf;

import com.mojang.logging.LogUtils;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.slf4j.Logger;

public final class LightChecksum {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkLightBudget");
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final int RADIUS = 8;
	private static boolean worked;
	private static int idle;
	private static int busyFrames;

	private LightChecksum() {
	}

	public static void onFrame(ClientLevel level) {
		LevelLightEngine engine = level.getChunkSource().getLightEngine();
		boolean busy = engine.hasLightWork();
		if (busy) {
			worked = true;
			busyFrames++;
			idle = 0;
			return;
		}
		if (!worked || ++idle != 120) return;
		worked = false;
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		int px = player.chunkPosition().x(), pz = player.chunkPosition().z();
		long sum = 0;
		int sections = 0, chunks = 0;
		for (int cx = px - RADIUS; cx <= px + RADIUS; cx++) {
			for (int cz = pz - RADIUS; cz <= pz + RADIUS; cz++) {
				if (!level.getChunkSource().hasChunk(cx, cz)) continue;
				chunks++;
				for (int sy = level.getMinSectionY(); sy <= level.getMaxSectionY(); sy++) {
					SectionPos pos = SectionPos.of(cx, sy, cz);
					for (LightLayer layer : LightLayer.values()) {
						DataLayer data = engine.getLayerListener(layer).getDataLayerData(pos);
						if (data == null) continue;
						sections++;
						long h = Arrays.hashCode(data.getData()) * 0x9E3779B97F4A7C15L + (pos.asLong() * 31 + layer.ordinal());
						h ^= h >>> 29;
						h *= 0xBF58476D1CE4E5B9L;
						h ^= h >>> 32;
						sum += h;
					}
				}
			}
		}
		LOGGER.info("[afterburner] checkLightBudget: idle checksum={} lightSections={} chunks={} busyFramesSinceStart={}",
				Long.toHexString(sum), sections, chunks, busyFrames);
	}
}

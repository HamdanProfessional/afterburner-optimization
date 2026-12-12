package com.afterburner.client.network;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

final class LightCompute {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final int WAIT_TICKS = 100;
	private static final int PER_TICK = 2;

	private static final Map<Long, Integer> WAITING = new HashMap<>();
	private static final Map<Long, Expected> EXPECTED = new HashMap<>();
	private static ClientLevel level;
	private static int tick;
	private static long chunks, values, wrong, edgeChunks, edgeWrong, edgeValues;

	private record Expected(ClientboundLightUpdatePacketData light, boolean[] edge, int[] checkAt) {
	}

	private LightCompute() {
	}

	static void init() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
			if (event.phase == TickEvent.Phase.END) tick(Minecraft.getInstance());
		});
	}

	private static long key(int x, int z) {
		return ChunkPos.asLong(x, z);
	}

	private static void forLevel(ClientLevel current) {
		if (current != level) {
			level = current;
			WAITING.clear();
			EXPECTED.clear();
		}
	}

	static void chunkLoaded(ClientLevel current, int x, int z) {
		forLevel(current);
		WAITING.put(key(x, z), tick);
	}

	static void expect(ClientLevel current, int x, int z, ClientboundLightUpdatePacketData light) {
		forLevel(current);
		EXPECTED.put(key(x, z), new Expected(light, new boolean[1], new int[] {-1}));
	}

	private static boolean loaded(ClientLevel current, int x, int z) {
		return current.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null;
	}

	private static void tick(Minecraft minecraft) {
		tick++;
		ClientLevel current = minecraft.level;
		if (current == null) {
			level = null;
			WAITING.clear();
			EXPECTED.clear();
			return;
		}
		forLevel(current);
		int started = 0;
		Iterator<Map.Entry<Long, Integer>> waiting = WAITING.entrySet().iterator();
		while (waiting.hasNext() && started < PER_TICK) {
			Map.Entry<Long, Integer> entry = waiting.next();
			int x = ChunkPos.getX(entry.getKey()), z = ChunkPos.getZ(entry.getKey());
			if (!loaded(current, x, z)) {
				waiting.remove();
				continue;
			}
			boolean surrounded = true;
			for (int dx = -1; dx <= 1 && surrounded; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if ((dx != 0 || dz != 0) && !loaded(current, x + dx, z + dz)) {
						surrounded = false;
						break;
					}
				}
			}
			if (!surrounded && tick - entry.getValue() < WAIT_TICKS) continue;
			waiting.remove();
			started++;
			compute(current, x, z, surrounded);
		}
		if (!EXPECTED.isEmpty() && tick % 10 == 0) checkReady(current);
	}

	private static void compute(ClientLevel current, int x, int z, boolean surrounded) {
		ChunkPos pos = new ChunkPos(x, z);
		Expected expected = EXPECTED.get(key(x, z));
		if (expected != null) {
			expected.edge()[0] = !surrounded;
			expected.checkAt()[0] = tick + 40;
		}
		current.queueLightUpdate(() -> {
			LevelLightEngine engine = current.getChunkSource().getLightEngine();
			engine.setLightEnabled(pos, false);
			engine.propagateLightSources(pos);
			engine.setLightEnabled(pos, true);
			for (int sx = x - 1; sx <= x + 1; sx++) {
				for (int sz = z - 1; sz <= z + 1; sz++) {
					for (int sy = current.getMinSection(); sy < current.getMaxSection(); sy++) Minecraft.getInstance().levelRenderer.setSectionDirty(sx, sy, sz);
				}
			}
		});
	}

	private static void checkReady(ClientLevel current) {
		LevelLightEngine engine = current.getChunkSource().getLightEngine();
		if (engine.hasLightWork()) return;
		Iterator<Map.Entry<Long, Expected>> it = EXPECTED.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Long, Expected> entry = it.next();
			Expected expected = entry.getValue();
			if (expected.checkAt()[0] < 0 || tick < expected.checkAt()[0]) continue;
			it.remove();
			int x = ChunkPos.getX(entry.getKey()), z = ChunkPos.getZ(entry.getKey());
			if (!loaded(current, x, z)) continue;
			compare(current, engine, x, z, expected);
		}
	}

	private static Map<Integer, byte[]> sections(BitSet mask, BitSet empty, List<byte[]> updates, int firstSectionY) {
		Map<Integer, byte[]> map = new HashMap<>();
		Iterator<byte[]> data = updates.iterator();
		for (int i = mask.nextSetBit(0); i >= 0; i = mask.nextSetBit(i + 1)) map.put(firstSectionY + i, data.next());
		for (int i = empty.nextSetBit(0); i >= 0; i = empty.nextSetBit(i + 1)) map.put(firstSectionY + i, new byte[2048]);
		return map;
	}

	private static void compare(ClientLevel current, LevelLightEngine engine, int x, int z, Expected expected) {
		int first = engine.getMinLightSection();
		ClientboundLightUpdatePacketData light = expected.light();
		long chunkValues = 0, chunkWrong = 0;
		for (LightLayer layer : LightLayer.values()) {
			Map<Integer, byte[]> sent = layer == LightLayer.SKY
					? sections(light.getSkyYMask(), light.getEmptySkyYMask(), light.getSkyUpdates(), first)
					: sections(light.getBlockYMask(), light.getEmptyBlockYMask(), light.getBlockUpdates(), first);
			for (Map.Entry<Integer, byte[]> section : sent.entrySet()) {
				SectionPos origin = SectionPos.of(x, section.getKey(), z);
				for (int index = 0; index < 4096; index++) {
					int lx = index & 15, lz = index >> 4 & 15, ly = index >> 8;
					byte b = section.getValue()[index >> 1];
					int want = (index & 1) == 0 ? b & 15 : b >> 4 & 15;
					int have = engine.getLayerListener(layer).getLightValue(new BlockPos(origin.minBlockX() + lx, origin.minBlockY() + ly, origin.minBlockZ() + lz));
					chunkValues++;
					if (want != have) chunkWrong++;
				}
			}
		}
		chunks++;
		values += chunkValues;
		wrong += chunkWrong;
		if (expected.edge()[0]) {
			edgeChunks++;
			edgeValues += chunkValues;
			edgeWrong += chunkWrong;
		}
		if (chunks % 25 == 0) {
			LOGGER.info("LIGHT VERIFY: {} chunks, {} of {} light values differ from the server's ({}%); of those, {} chunks without all neighbours: {} of {}",
					chunks, wrong, values, String.format("%.3f", values == 0 ? 0.0 : 100.0 * wrong / values), edgeChunks, edgeWrong, edgeValues);
		}
	}
}

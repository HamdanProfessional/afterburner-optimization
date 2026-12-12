package com.afterburner.network;

import com.afterburner.Afterburner;
import com.afterburner.mixin.network.HeightmapScanAccessor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class HeightmapCheck {
	private static final int EVERY_TICKS = Integer.getInteger("afterburner.checkHeightmapsEvery", 100);
	private static final EnumSet<Heightmap.Types> SENT = Arrays.stream(Heightmap.Types.values())
			.filter(Heightmap.Types::sendToClient).collect(Collectors.toCollection(() -> EnumSet.noneOf(Heightmap.Types.class)));
	private static int ticks;
	private static long checked, differing;

	private HeightmapCheck() {
	}

	public static void tick(MinecraftServer server) {
		if (++ticks % EVERY_TICKS != 0) return;
		long before = checked, beforeDiff = differing;
		for (ServerLevel level : server.getAllLevels()) {
			List<LevelChunk> chunks = java.util.stream.StreamSupport.stream(((HeightmapScanAccessor) level.getChunkSource().chunkMap).afterburner$all().spliterator(), false)
					.map(ChunkHolder::getChunkToSend).filter(c -> c != null).toList();
			for (LevelChunk chunk : chunks) check(level, chunk);
		}
		if (checked != before) {
			Afterburner.LOGGER.info("Heightmap check: {} chunks this round, {} differing; {} chunks and {} differing in all", checked - before,
					differing - beforeDiff, checked, differing);
		}
	}

	private static void check(ServerLevel level, LevelChunk chunk) {
		checked++;
		ClientboundLevelChunkPacketData data = new ClientboundLevelChunkPacketData(chunk);
		LevelChunk bare = new LevelChunk(level, chunk.getPos());
		FriendlyByteBuf buffer = data.getReadBuffer();
		for (LevelChunkSection section : bare.getSections()) section.read(buffer);
		Heightmap.primeHeightmaps(bare, SENT);
		Map<Heightmap.Types, long[]> sent = new java.util.EnumMap<>(Heightmap.Types.class);
		for (Heightmap.Types type : Heightmap.Types.values()) {
			if (data.getHeightmaps().contains(type.getSerializationKey(), net.minecraft.nbt.Tag.TAG_LONG_ARRAY)) sent.put(type, data.getHeightmaps().getLongArray(type.getSerializationKey()));
		}
		boolean differs = !sent.keySet().containsAll(SENT);
		for (Map.Entry<Heightmap.Types, long[]> entry : sent.entrySet()) {
			Heightmap mine = bare.getOrCreateHeightmapUnprimed(entry.getKey());
			if (Arrays.equals(entry.getValue(), mine.getRawData())) continue;
			differs = true;
			int shown = 0;
			for (int z = 0; z < 16 && shown < 3; z++) {
				for (int x = 0; x < 16 && shown < 3; x++) {
					int server = chunk.getHeight(entry.getKey(), x, z), computed = bare.getHeight(entry.getKey(), x, z);
					if (server != computed) {
						shown++;
						Afterburner.LOGGER.warn("Heightmap {} differs in chunk {} at {}, {}: server {}, worked out {}", entry.getKey(),
								chunk.getPos(), x, z, server, computed);
					}
				}
			}
		}
		if (differs) differing++;
	}
}

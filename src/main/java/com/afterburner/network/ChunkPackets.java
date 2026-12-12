package com.afterburner.network;

import com.afterburner.Checks;
import com.afterburner.DevCounters;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class ChunkPackets {
	public interface Shared {
		long ab$stamp();

		SPacketChunkData ab$packet();

		long ab$packetStamp();

		int ab$packetTick();

		void ab$keep(SPacketChunkData packet, long stamp, int tick);
	}

	public interface Contents {
		byte[] ab$buffer();

		List<NBTTagCompound> ab$blockEntities();
	}

	private static final boolean SHARE_PACKING = com.afterburner.Features.SHARED_CHUNK_COMPRESSION.enabled();
	private static final int MAX_AGE = 100;
	private static final int MAX_KEPT = 1024;
	private static final ArrayDeque<Shared> KEPT = new ArrayDeque<>();

	public ChunkPackets() {
	}

	public static SPacketChunkData packet(Chunk chunk, int sections) {
		MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
		if (sections != 65535 || server == null || !server.isCallingFromMinecraftThread()) return new SPacketChunkData(chunk, sections);
		int tick = server.getTickCounter();
		if (server.getCurrentPlayerCount() < 2) {
			forgetAll();
			return new SPacketChunkData(chunk, sections);
		}
		forgetOld(tick);
		Shared shared = (Shared) chunk;
		SPacketChunkData packet = shared.ab$packet();
		if (packet != null && shared.ab$packetStamp() == shared.ab$stamp() && tick - shared.ab$packetTick() <= MAX_AGE) {
			if (DevCounters.ON) DevCounters.CHUNK_PACKETS_SHARED.increment();
			if (Checks.SHARED_CHUNKS.on) check(chunk, packet);
			return packet;
		}
		long stamp = shared.ab$stamp();
		packet = new SPacketChunkData(chunk, sections);
		if (SHARE_PACKING) PackedPackets.share(packet);
		if (DevCounters.ON) DevCounters.CHUNK_PACKETS_BUILT.increment();
		if (shared.ab$packet() == null) KEPT.add(shared);
		shared.ab$keep(packet, stamp, tick);
		return packet;
	}

	private static void check(Chunk chunk, SPacketChunkData kept) {
		Contents was = (Contents) kept, now = (Contents) new SPacketChunkData(chunk, 65535);
		boolean blocks = Arrays.equals(was.ab$buffer(), now.ab$buffer());
		Checks.SHARED_CHUNKS.count(blocks, "blocks, light or biomes of chunk " + chunk.x + "," + chunk.z);
		if (!was.ab$blockEntities().equals(now.ab$blockEntities())) {
			DevCounters.CHUNK_PACKETS_BLOCK_ENTITIES_DIFFERED.increment();
		}
	}

	@SubscribeEvent
	public void serverTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
		if (server == null || server.getTickCounter() % 20 != 0) return;
		if (server.getCurrentPlayerCount() < 2) forgetAll();
		else forgetOld(server.getTickCounter());
	}

	private static void forgetAll() {
		Shared kept;
		while ((kept = KEPT.poll()) != null) kept.ab$keep(null, 0, 0);
	}

	private static void forgetOld(int tick) {
		Shared oldest;
		while ((oldest = KEPT.peek()) != null && (KEPT.size() > MAX_KEPT || tick - oldest.ab$packetTick() > MAX_AGE)) {
			KEPT.poll();
			oldest.ab$keep(null, 0, 0);
		}
	}
}

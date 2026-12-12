package com.afterburner.network;

import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public final class ChunkPackets {
	public interface Shared {
		void afterburner$changed();

		long afterburner$stamp();

		@Nullable ClientboundLevelChunkWithLightPacket afterburner$packet();

		long afterburner$packetStamp();

		int afterburner$packetTick();

		void afterburner$keep(@Nullable ClientboundLevelChunkWithLightPacket packet, long stamp, int tick);
	}

	public interface LightChanges {
		Queue<Shared> afterburner$lightChanged();
	}

	private static final int MAX_AGE = 100;
	private static final int MAX_KEPT = 1024;
	private static final AtomicLong STAMPS = new AtomicLong();
	private static final ArrayDeque<Shared> KEPT = new ArrayDeque<>();

	private ChunkPackets() {
	}

	public static long nextStamp() {
		return STAMPS.incrementAndGet();
	}

	public static ClientboundLevelChunkWithLightPacket packet(ServerLevel level, LevelChunk chunk, Supplier<ClientboundLevelChunkWithLightPacket> build) {
		if (!level.getServer().isSameThread()) return build.get();
		int tick = level.getServer().getTickCount();
		if (level.getServer().getPlayerCount() < 2) {
			forgetAll();
			return build.get();
		}
		forgetOld(tick);
		Shared shared = (Shared) chunk;
		ClientboundLevelChunkWithLightPacket packet = shared.afterburner$packet();
		if (packet != null && shared.afterburner$packetStamp() == shared.afterburner$stamp() && tick - shared.afterburner$packetTick() <= MAX_AGE) {
			return packet;
		}
		long stamp = shared.afterburner$stamp();
		packet = build.get();
		if ((Object) packet instanceof PackedChunks.Packable packable) packable.afterburner$markShared();
		if (shared.afterburner$packet() == null) KEPT.add(shared);
		shared.afterburner$keep(packet, stamp, tick);
		return packet;
	}

	public static void sweep(int tick, int players) {
		if (players < 2) forgetAll();
		else forgetOld(tick);
	}

	private static void forgetAll() {
		Shared kept;
		while ((kept = KEPT.poll()) != null) kept.afterburner$keep(null, 0, 0);
	}

	private static void forgetOld(int tick) {
		Shared oldest;
		while ((oldest = KEPT.peek()) != null && (KEPT.size() > MAX_KEPT || tick - oldest.afterburner$packetTick() > MAX_AGE)) {
			KEPT.poll();
			oldest.afterburner$keep(null, 0, 0);
		}
	}

	public static @Nullable Shared chunkOf(@Nullable ChunkHolder holder) {
		if (holder == null) return null;
		ChunkAccess chunk = holder.getLatestChunk();
		if (chunk instanceof ImposterProtoChunk imposter) chunk = imposter.getWrapped();
		return chunk instanceof LevelChunk ? (Shared) chunk : null;
	}
}
